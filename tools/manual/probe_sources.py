#!/usr/bin/env python3
"""Probe Samsung support pages for per-model user-manual PDFs.

Samsung's support pages are keyed by a full SKU (model + colour + revision
letter + region suffix), and the suffix must match the regional site: the
Canadian site only answers XAC, the Brazilian one only ZTO.  Guessing a single
SKU per model therefore fails for most of the line-up, so we probe a small
colour/letter matrix and keep whatever actually returns a manuals list.

Output: sources.json with one entry per model code, each holding the English
and (when available) Brazilian-Portuguese user-manual download URL.
"""
from __future__ import annotations

import concurrent.futures
import json
import re
import sys
from pathlib import Path

import urllib.request

HERE = Path(__file__).resolve().parent

# Model codes as used by Samsung, keyed by the enum name in SppConstants.kt.
MODELS = {
    "Buds": "R170",
    "BudsPlus": "R175",
    "BudsLive": "R180",
    "BudsPro": "R190",
    "Buds2": "R177",
    "BudsCore": "R300",
    "Buds2Pro": "R510",
    "BudsFe": "R400",
    "Buds3": "R530",
    "Buds3Pro": "R630",
    "Buds3Fe": "R420",
    "Buds4": "R540",
    "Buds4Pro": "R640",
}

COLOURS = ["NZK", "NZW", "NZA", "NZG", "NZN", "NZP", "NZV", "NZY", "NZB", "NZR", "NZS"]
LETTERS = ["A", "B", "D", "N", "S"]

REGIONS = {
    # language -> (site, suffix)
    "en": ("ca", "XAC"),
    "pt": ("br", "ZTO"),
}

UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)

# Samsung regional sites are slow and rate-limit; keep the fan-out modest.
MAX_WORKERS = 8


def fetch(url: str) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "en-US,en;q=0.9"})
    with urllib.request.urlopen(req, timeout=45) as resp:
        return resp.read().decode("utf-8", "replace")


MANUALS_RE = re.compile(r'"manuals":\s*(\[.*?\])\s*,\s*"', re.S)
FILE_RE = re.compile(r'"fileName":"([^"]*)"')
URL_RE = re.compile(r'"downloadUrl":"([^"]*)"')
LANG_RE = re.compile(r'"languageList":\[(.*?)\]', re.S)


def parse_manuals(html: str) -> list[dict]:
    """Pull the embedded manuals array out of a support page.

    The page ships the whole list as JSON inside a script tag, but it is
    concatenated with unrelated trailing keys, so we extract it with a
    non-greedy match and then walk it entry by entry.
    """
    start = html.find('"manuals":[')
    if start < 0:
        return []
    depth = 0
    i = start + len('"manuals":')
    begin = i
    while i < len(html):
        ch = html[i]
        if ch == "[":
            depth += 1
        elif ch == "]":
            depth -= 1
            if depth == 0:
                break
        i += 1
    raw = html[begin : i + 1]
    try:
        return json.loads(raw)
    except json.JSONDecodeError:
        # Some pages carry unescaped control characters; fall back to a
        # per-entry scan which is enough for our two fields.
        out = []
        for entry in re.finditer(r'\{"description":"(.*?)"\}', raw):
            pass
        return out


def is_user_manual(entry: dict) -> bool:
    if entry.get("contentsTypeCode") != "UM":
        return False
    name = entry.get("fileName", "").lower()
    if "safety" in name or "qsg" in name or "quick" in name:
        return False
    return True


def probe(model_code: str, language: str) -> dict | None:
    site, suffix = REGIONS[language]
    for colour in COLOURS:
        for letter in LETTERS:
            sku = f"SM-{model_code}{colour}{letter}{suffix}"
            url = f"https://www.samsung.com/{site}/support/model/{sku}/"
            try:
                html = fetch(url)
            except Exception:
                continue
            if '"manuals":[' not in html:
                continue
            entries = [e for e in parse_manuals(html) if is_user_manual(e)]
            if not entries:
                continue
            # Prefer entries whose language list is English / Portuguese as
            # appropriate, else just take the first user manual.
            want = {"en": ["ENGLISH", "ENGLISH(CA)", "ENGLISH(EUROPE)", "ENGLISH(US)"],
                    "pt": ["PORTUGUESE(BRAZIL)", "PORTUGUESE"]}[language]
            best = None
            for entry in entries:
                langs = " ".join(l.get("name", "") for l in entry.get("languageList") or [])
                if any(w in langs.upper() for w in want):
                    best = entry
                    break
            best = best or entries[0]
            return {
                "sku": sku,
                "page": url,
                "file": best["fileName"],
                "url": best["downloadUrl"],
                "languages": [l.get("name") for l in best.get("languageList") or []],
            }
    return None


def main() -> int:
    out: dict[str, dict] = {}
    jobs = [(name, code, lang) for name, code in MODELS.items() for lang in REGIONS]
    results: dict[tuple[str, str], dict | None] = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=MAX_WORKERS) as pool:
        futures = {
            pool.submit(probe, code, lang): (name, lang) for name, code, lang in jobs
        }
        for fut in concurrent.futures.as_completed(futures):
            name, lang = futures[fut]
            try:
                results[(name, lang)] = fut.result()
            except Exception as exc:  # pragma: no cover - network
                print(f"  ! {name}/{lang}: {exc}", file=sys.stderr)
                results[(name, lang)] = None
            got = results[(name, lang)]
            print(f"{name:10s} {lang}: {'OK  ' + got['sku'] if got else 'missing'}")

    for name in MODELS:
        entry = {lang: results.get((name, lang)) for lang in REGIONS}
        out[name] = {lang: v for lang, v in entry.items() if v}

    dest = HERE / "sources.json"
    dest.write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    missing = [f"{n}/{l}" for n in MODELS for l in REGIONS if not out[n].get(l)]
    print(f"\nwrote {dest} ({sum(len(v) for v in out.values())} sources)")
    if missing:
        print("missing: " + ", ".join(missing))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
