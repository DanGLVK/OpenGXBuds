#!/usr/bin/env python3
"""Build the English Galaxy Buds Core guide from the Buds FE one.

Samsung publishes no English user guide for the Buds Core (SM-R410); the same
hardware ships as the Buds FE (SM-R400) elsewhere and the two guides are the
same document with different names in it. Rather than machine-translating the
Portuguese Core guide, this takes the English Buds FE guide and renames the
product throughout, which keeps the wording official.

Only the naming is rewritten; the structure and content stay the Buds FE
guide's. The generated file records where it came from so a future official
PDF can replace it cleanly.
"""
from __future__ import annotations

import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[1] / "app/src/main/assets/manual"

REPLACEMENTS = [
    ("Galaxy Buds FE Manager", "Galaxy Buds Core Manager"),
    ("Galaxy Buds FE", "Galaxy Buds Core"),
    ("Galaxy Buds FE's", "Galaxy Buds Core's"),
    ("Buds FE", "Buds Core"),
    ("SM-R400N", "SM-R410"),
    ("SM-R400", "SM-R410"),
    ("R400", "R410"),
]


def rewrite(value):
    if isinstance(value, str):
        for old, new in REPLACEMENTS:
            value = value.replace(old, new)
        return value
    if isinstance(value, list):
        return [rewrite(item) for item in value]
    if isinstance(value, dict):
        return {key: rewrite(item) for key, item in value.items()}
    return value


def main() -> int:
    source = ASSETS / "BudsFe_en.json"
    doc = json.loads(source.read_text(encoding="utf-8"))
    doc = rewrite(doc)
    doc["model"] = "BudsCore"
    doc["lang"] = "en"
    doc["source"] = {
        "fileName": "R400N_UG_CA_ENG_D5.pdf",
        "url": doc["source"]["url"],
        "derivedFrom": "BudsFe_en",
        "note": "No English Buds Core guide exists; text taken from the Buds FE "
                "guide with the product name replaced.",
    }
    dest = ASSETS / "BudsCore_en.json"
    dest.write_text(json.dumps(doc, ensure_ascii=False, indent=1), encoding="utf-8")

    leftovers = re.findall(
        r"Buds FE|\bFE\b|R400",
        json.dumps({k: v for k, v in doc.items() if k != "source"}, ensure_ascii=False),
    )
    print(f"wrote {dest} ({len(doc['chapters'])} chapters, {dest.stat().st_size // 1024} KB)")
    if leftovers:
        print(f"unreplaced references: {sorted(set(leftovers))}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
