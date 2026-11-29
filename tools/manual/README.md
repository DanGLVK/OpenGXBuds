# Tips and user manual content

Both pieces live in `app/src/main/assets/` and are **generated, never
committed** (`.gitignore` excludes them):

* `tips/tips.json` — the "Tips" cards, gated per model.
* `manual/<Model>_<lang>.json` — the user guide, one file per model and
  language (`en`, `pt`).

They are Samsung's text, so they are produced locally from Samsung's own
material instead of being shipped in the repository. A build without them still
works: the app hides the "User manual" entry rather than offering a dead end.

Everything at once:

```
./tools/make_assets.sh                        # guides
./tools/make_assets.sh --apk ~/Buds.apk       # guides + tips
```

or let Gradle run it before the assets are merged:

```
./gradlew assembleStandaloneRelease -PfetchManuals=true
```

Do not edit the JSON by hand.

## User guides

`probe_sources.py` finds the official PDF for each model by walking a small
SKU matrix (Samsung pages are keyed by full SKU, and the region suffix must
match the site: `XAC` for the Canadian site, `ZTO` for the Brazilian one).
It writes `sources.json`.

`build_manuals.py` downloads those PDFs and converts them. Structure comes from
the PDF itself rather than from `pdftotext` whitespace:

* the table of contents gives the chapter → section map;
* the running page header (or the chapter banner on a chapter's first page)
  names the chapter;
* headings are set in a larger face than body copy;
* bullets are a separate glyph element; steps are a standalone number;
* diagram callouts are short lines set smaller than body copy and are dropped.

```
python3 tools/manual/probe_sources.py      # only when the model list changes
python3 tools/manual/build_manuals.py      # all models
python3 tools/manual/build_manuals.py Buds3Pro   # one model
```

PDFs are cached in `tools/manual/.cache/` (git-ignored) and are not committed.

Brazilian pages are keyed by SKUs ending in `PZTO` (`SM-R510NZAPZTO`), not the
`AZTO`/`GZTO` forms the Canadian site uses, so `probe_sources.py` only covers
the English side — the Portuguese sources in `sources.json` were curated by
hand from those pages.

`BudsCore` has no English edition on any of Samsung's sites that serve these
pages, and the Buds Core is the Buds FE under another name, so
`derive_buds_core_en.py` writes `BudsCore_en.json` from `BudsFe_en.json` with
the product renamed. Rebuild the FE guide before re-deriving.

`Buds4`/`Buds4Pro` share one document, as do `Buds3`/`Buds3Pro`.

## Tips

`extract_tips.py` pulls the exact wording out of the Galaxy Wearable APK
(string resources carry English and pt-BR), following the `TIPS` list at the
top of the script for which resources make up each tip and which models it
applies to.

```
python3 tools/tips/extract_tips.py "/path/to/Galaxy Buds FE_8.5.*.apk"
```

A tip with a non-empty `models` list only shows for those `Models` enum entries;
`feature` additionally requires the connected device to report that
`Features` entry.
