#!/usr/bin/env python3
"""Convert Samsung's per-model user-guide PDFs into the JSON the app renders.

The PDFs are text frames, so the structure is recoverable without OCR:

  * the table of contents lists every chapter and section with a page number,
    which gives an exact chapter -> section map and lets a chapter that starts
    mid-page be placed correctly;
  * each page repeats a running header (or shows a chapter banner on the
    chapter's first page) naming the chapter;
  * section headings use a noticeably larger face than body copy;
  * bullets are a separate glyph element, indented less than their text;
  * numbered steps are a standalone number followed by the step text.

`pdftohtml -xml` exposes top/left/font per element, far more reliable than
guessing column widths from `pdftotext -layout` whitespace.
"""
from __future__ import annotations

import html
import json
import re
import subprocess
import sys
import urllib.request
from collections import Counter
from pathlib import Path

HERE = Path(__file__).resolve().parent
CACHE = HERE / ".cache"
ASSETS = HERE.parents[1] / "app/src/main/assets/manual"

UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)

TEXT_RE = re.compile(
    r'<text top="(-?\d+)" left="(-?\d+)" width="(-?\d+)" height="(-?\d+)" '
    r'font="(\d+)">(.*?)</text>',
    re.S,
)
FONT_RE = re.compile(r'<fontspec id="(\d+)" size="(\d+)"')
TAG_RE = re.compile(r"<[^>]+>")

BULLET_GLYPHS = {"•", "●", "·", "◦", "‣", "▪", "\u25cf"}
NUMBER_RE = re.compile(r"^\d{1,2}\s*$")
TOC_ENTRY_RE = re.compile(r"^(\d{1,3})\s+(.+)$")


def fetch_pdf(url: str, dest: Path) -> Path:
    if dest.exists() and dest.stat().st_size > 10_000:
        return dest
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=90) as resp:
        data = resp.read()
    if not data.startswith(b"%PDF"):
        raise RuntimeError(f"not a PDF: {url}")
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(data)
    return dest


def extract_xml(pdf: Path) -> str:
    """pdftohtml -xml without rasterising the illustrations.

    The output name is derived by hand rather than with `with_suffix`, which
    treats the revision in `..._Rev.1.2.pdf` as a suffix and writes
    `..._Rev.1.xml`.
    """
    xml = Path(str(pdf)[: -len(".pdf")] + ".xml")
    if xml.exists() and xml.stat().st_size > 5_000:
        return xml.read_text(encoding="utf-8", errors="replace")
    subprocess.run(
        ["pdftohtml", "-xml", "-i", "-q", "-hidden", "-nodrm", str(pdf), str(pdf)[: -len(".pdf")]],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    return xml.read_text(encoding="utf-8", errors="replace")


class Node:
    __slots__ = ("top", "left", "width", "size", "text")

    def __init__(self, top: int, left: int, width: int, size: int, text: str):
        self.top, self.left, self.width, self.size, self.text = top, left, width, size, text

    def __repr__(self) -> str:  # pragma: no cover - debugging aid
        return f"Node({self.top},{self.left},{self.size},{self.text!r})"


def parse_pages(xml: str) -> list[list[Node]]:
    fonts = {int(i): int(s) for i, s in FONT_RE.findall(xml)}
    pages: list[list[Node]] = []
    for chunk in xml.split("<page ")[1:]:
        nodes: list[Node] = []
        for top, left, width, _h, font, raw in TEXT_RE.findall(chunk):
            text = html.unescape(TAG_RE.sub("", raw)).strip()
            if not text:
                continue
            nodes.append(Node(int(top), int(left), int(width), fonts.get(int(font), 10), text))
        pages.append(nodes)
    return pages


def body_size(pages: list[list[Node]]) -> int:
    """Most common font size weighted by characters, excluding header bands."""
    counter: Counter[int] = Counter()
    for page in pages:
        for n in page:
            if 140 < n.top < 1150:
                counter[n.size] += len(n.text)
    return counter.most_common(1)[0][0] if counter else 10


def group_lines(nodes: list[Node], body: int, tol: int | None = None) -> list[list[Node]]:
    tol = tol if tol is not None else max(8, body // 2)
    lines: list[list[Node]] = []
    for n in sorted(nodes, key=lambda n: (n.top, n.left)):
        if lines and abs(lines[-1][0].top - n.top) <= tol:
            lines[-1].append(n)
        else:
            lines.append([n])
    for line in lines:
        line.sort(key=lambda n: n.left)
    return lines


def line_text(line: list[Node]) -> str:
    out = ""
    prev: Node | None = None
    for n in line:
        if prev is not None:
            gap = n.left - (prev.left + prev.width)
            if gap > max(2, prev.size // 8) and not out.endswith(" "):
                out += " "
        out += n.text
        prev = n
    return out


def norm(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip().lower()


def parse_toc(pages: list[list[Node]]) -> tuple[dict[str, str], list[str], set[int]]:
    """Read the table of contents: section title -> chapter title.

    Contents pages put chapter titles in a larger face and list sections as
    "page number  title" in narrow columns. Columns must be split *before*
    grouping lines, because two columns share vertical positions.
    """
    for index, page in enumerate(pages[:8]):
        nodes = [n for n in page if 120 < n.top < 1150]
        if len(nodes) < 12:
            continue

        columns: list[list[Node]] = []
        for n in sorted(nodes, key=lambda n: n.left):
            if columns and n.left - columns[-1][0].left <= 60:
                columns[-1].append(n)
            else:
                columns.append([n])
        if len(columns) > 3:
            continue

        small = min(n.size for n in nodes)
        chapters: list[str] = []
        section_to_chapter: dict[str, str] = {}
        numbered = 0
        for column in columns:
            column.sort(key=lambda n: n.top)
            last_chapter: str | None = None
            last_section: str | None = None
            last_top = -100
            for line in group_lines(column, 10, tol=12):
                text = line_text(line).strip()
                if not text:
                    continue
                size = max(n.size for n in line)
                match = TOC_ENTRY_RE.match(text)
                if match:
                    title = match.group(2).strip()
                    if not title or len(title) > 90:
                        continue
                    numbered += 1
                    if last_chapter is not None:
                        section_to_chapter[norm(title)] = last_chapter
                    last_section = title
                    last_top = line[0].top
                    continue
                if size > small * 1.25:
                    # A chapter title that wrapped onto a second line keeps the
                    # same face and follows immediately.
                    if last_chapter is not None and line[0].top - last_top < 45:
                        merged = f"{last_chapter} {text}"
                        chapters[-1] = merged
                        for key, value in list(section_to_chapter.items()):
                            if value == last_chapter:
                                section_to_chapter[key] = merged
                        last_chapter = merged
                        last_top = line[0].top
                        continue
                    last_chapter = text
                    last_section = None
                    chapters.append(text)
                    last_top = line[0].top
                    continue
                # Wrapped remainder of the previous title.
                if last_section is not None and len(last_section) < 60:
                    merged = f"{last_section} {text}"
                    owner = section_to_chapter.pop(norm(last_section), None)
                    if owner is not None:
                        section_to_chapter[norm(merged)] = owner
                    last_section = merged
                elif last_chapter is not None and chapters:
                    merged = f"{last_chapter} {text}"
                    chapters[-1] = merged
                    for key, value in list(section_to_chapter.items()):
                        if value == last_chapter:
                            section_to_chapter[key] = merged
                    last_chapter = merged
                last_top = line[0].top
        if numbered >= 5 and len(chapters) >= 2:
            return section_to_chapter, chapters, {index}
    return {}, [], set()


def clean_page(page: list[Node]) -> list[Node]:
    return [n for n in page if 80 < n.top < 1180]


def is_figure_label(n: Node, body: int) -> bool:
    # Diagram callouts are short and set in a smaller face than body copy (or,
    # in the right column, at an intermediate size). Left in, they interleave
    # with real sentences and produce nonsense paragraphs.
    if n.text.endswith((".", ":", "?", "!")) or len(n.text) > 40:
        return False
    return n.size < body * 0.95 or (n.size < body * 1.3 and n.left > 380)


def heading_level(line: list[Node], body: int) -> int:
    size = max(n.size for n in line)
    if size >= body * 1.8:
        return 2
    if size >= body * 1.3:
        return 1
    return 0


def convert(pages: list[list[Node]]) -> dict:
    body = body_size(pages)
    section_to_chapter, toc_chapters, toc_pages = parse_toc(pages)
    chapter_names = {norm(t) for t in toc_chapters}
    toc_order = {norm(t): i for i, t in enumerate(toc_chapters)}

    chapters: list[dict] = []
    chapter: dict | None = None
    chapter_index = -1
    section: dict | None = None
    buf: list[str] = []
    kind = ""
    last_top = -10_000
    last_left = 0
    item_open = False
    pending: list[str] = []
    pending_top = -10_000

    def toc_owner(text: str) -> str | None:
        key = norm(text)
        if key in section_to_chapter:
            return section_to_chapter[key]
        best: tuple[int, str] | None = None
        for title, owner in section_to_chapter.items():
            if len(key) < 10 or len(title) < 10:
                continue
            if title.startswith(key) or key.startswith(title):
                delta = abs(len(title) - len(key))
                if best is None or delta < best[0]:
                    best = (delta, owner)
        return best[1] if best else None

    def start_chapter(title: str) -> None:
        nonlocal chapter, chapter_index, section
        wanted = toc_order.get(norm(title))
        # The running header is a strong signal but not infallible: a note that
        # mentions another chapter's name must not rewind the document.
        if wanted is not None and wanted < chapter_index:
            return
        if chapter is not None and norm(chapter["title"]) == norm(title):
            return
        chapter = {"title": title, "sections": []}
        chapters.append(chapter)
        chapter_index = wanted if wanted is not None else chapter_index + 1
        section = None

    def ensure_section() -> bool:
        nonlocal section
        if chapter is None:
            return False
        if section is None:
            section = {"title": "", "blocks": []}
            chapter["sections"].append(section)
        return True

    def flush() -> None:
        nonlocal buf, kind, item_open
        if not buf:
            buf, kind, item_open = [], "", False
            return
        text = re.sub(r"\s+", " ", " ".join(buf)).strip()
        buf, item_open = [], False
        if text and section is not None:
            section["blocks"].append({"type": kind or "p", "text": text})
        kind = ""

    def commit_heading() -> None:
        nonlocal pending, section
        if not pending:
            return
        title = re.sub(r"\s+", " ", " ".join(pending)).strip()
        pending = []
        if not title:
            return
        if chapter is None:
            start_chapter(title)
            return
        section = {"title": title, "blocks": []}
        chapter["sections"].append(section)

    for index, page in enumerate(pages):
        if index in toc_pages:
            continue
        nodes = clean_page(page)
        if not nodes:
            continue

        # Never merge a heading with one on the previous page: tops are
        # page-relative, so the comparison would look like zero distance.
        flush()
        commit_heading()

        # The running header (or a chapter's first-page banner) is the topmost
        # item on the page; anything further down is body copy that happens to
        # name a chapter.
        min_top = min(n.top for n in nodes)
        head_nodes = sorted((n for n in nodes if n.top - min_top <= 6), key=lambda n: n.left)
        head_text = line_text(head_nodes).strip()
        header = head_text if min_top < 150 and norm(head_text) in chapter_names else ""

        if header and (chapter is None or norm(header) != norm(chapter["title"])):
            flush()
            commit_heading()
            start_chapter(header)

        for line in group_lines(nodes, body):
            text = line_text(line).strip()
            if not text:
                continue
            first = line[0]

            if is_figure_label(first, body) and len(line) == 1:
                flush()
                continue
            if re.fullmatch(r"[ivxlcdm]{1,4}|\d{1,3}", text, re.I):
                continue
            if "www.samsung.com" in text.lower():
                continue

            if heading_level(line, body) >= 1:
                flush()
                if pending and first.top - pending_top <= body * 2.0:
                    pending.append(text)
                else:
                    commit_heading()
                    pending = [text]
                pending_top = first.top
                continue

            commit_heading()

            if not ensure_section():
                continue

            if first.text in BULLET_GLYPHS or text[:1] in BULLET_GLYPHS:
                flush()
                body_text = text.lstrip("".join(BULLET_GLYPHS)).strip()
                if body_text:
                    buf, kind, item_open = [body_text], "ul", True
                    last_top, last_left = first.top, first.left
                continue

            if NUMBER_RE.match(first.text) and len(line) > 1:
                flush()
                step = " ".join(n.text for n in line[1:]).strip()
                section["blocks"].append(
                    {"type": "step", "text": f"{first.text.strip()}. {step}"}
                )
                continue

            if kind == "ul" and item_open and first.top - last_top <= body * 2.2:
                buf.append(text)
                last_top, last_left = first.top, first.left
                continue

            new_para = (
                kind != "p"
                or abs(first.left - last_left) > body * 2
                or first.top - last_top > body * 2.2
            )
            if new_para:
                flush()
                buf, kind = [text], "p"
            else:
                buf.append(text)
            last_top, last_left = first.top, first.left

    flush()
    commit_heading()

    # A heading that wrapped onto a line below an illustration arrives as a
    # separate, fragment-shaped section ("pela primeira vez", "Pro)"). Fold it
    # back into the section it belongs to.
    for ch in chapters:
        merged_sections: list[dict] = []
        for sec in ch["sections"]:
            title = sec["title"].strip()
            fragment = bool(title) and (
                title[0].islower()
                or title[0] in "()"
                or (title.endswith(")") and "(" not in title and len(title) < 12)
            )
            if fragment and merged_sections:
                prev = merged_sections[-1]
                prev["title"] = f"{prev['title'].rstrip()} {title}".strip()
                prev["blocks"].extend(sec["blocks"])
                continue
            merged_sections.append(sec)
        ch["sections"] = merged_sections

    result: list[dict] = []
    for ch in chapters:
        sections = []
        for sec in ch["sections"]:
            blocks: list[dict] = []
            for block in sec["blocks"]:
                if block["type"] in ("p", "step") and not block.get("text"):
                    continue
                if blocks and blocks[-1]["type"] == "ul" and block["type"] == "ul":
                    blocks[-1]["items"].append(block["text"])
                elif block["type"] == "ul":
                    blocks.append({"type": "ul", "items": [block["text"]]})
                else:
                    blocks.append(block)
            if blocks:
                sections.append({"title": sec["title"], "blocks": blocks})
        if sections:
            result.append({"title": ch["title"], "sections": sections})
    if result and sum(len(sec["blocks"]) for sec in result[0]["sections"]) < 2:
        result = result[1:]
    return {"chapters": result}


def main(argv: list[str]) -> int:
    only = set(argv[1:]) or None
    sources = json.loads((HERE / "sources.json").read_text(encoding="utf-8"))
    ASSETS.mkdir(parents=True, exist_ok=True)
    CACHE.mkdir(parents=True, exist_ok=True)

    for model, langs in sources.items():
        if only and model not in only:
            continue
        for lang, src in langs.items():
            pdf = CACHE / src["file"]
            print(f"{model:10s} {lang}  {src['file']}", end="", flush=True)
            try:
                fetch_pdf(src["url"], pdf)
                doc = convert(parse_pages(extract_xml(pdf)))
            except Exception as exc:
                print(f"  FAILED: {exc}")
                continue
            doc = {
                "model": model,
                "lang": lang,
                "source": {"fileName": src["file"], "url": src["url"]},
                **doc,
            }
            dest = ASSETS / f"{model}_{lang}.json"
            dest.write_text(json.dumps(doc, ensure_ascii=False, indent=1), encoding="utf-8")
            chars = sum(
                len(b.get("text", "")) + sum(len(i) for i in b.get("items", []))
                for c in doc["chapters"]
                for s in c["sections"]
                for b in s["blocks"]
            )
            print(f"  -> {len(doc['chapters'])} chapters, {chars} chars, {dest.stat().st_size // 1024} KB")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
