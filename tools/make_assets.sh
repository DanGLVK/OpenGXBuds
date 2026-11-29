#!/usr/bin/env bash
#
# Generates the bundled help content: the tips and the per-model user guides.
#
# Neither is committed (see .gitignore) because both are Samsung's text. This
# script downloads the guides Samsung publishes, converts them to the JSON the
# app reads, and extracts the tip copy from the Galaxy Wearable APK.
#
#   ./tools/make_assets.sh                    # guides only
#   ./tools/make_assets.sh --apk ~/Buds.apk   # guides + tips
#   ./tools/make_assets.sh --force            # rebuild everything
#
# Requires python3 and poppler's pdftohtml/pdftotext.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

apk=""
force=0
while [[ $# -gt 0 ]]; do
    case "$1" in
        --apk) apk="${2:?--apk needs a path}"; shift 2 ;;
        --apk=*) apk="${1#*=}"; shift ;;
        --force) force=1; shift ;;
        -h|--help) sed -n '2,15p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *) echo "unknown argument: $1" >&2; exit 2 ;;
    esac
done

command -v python3 >/dev/null || { echo "python3 is required" >&2; exit 1; }
command -v pdftohtml >/dev/null || { echo "pdftohtml (poppler) is required" >&2; exit 1; }

manuals="app/src/main/assets/manual"
tips="app/src/main/assets/tips"

if [[ $force -eq 1 ]]; then
    rm -rf "$manuals" "$tips"
fi

echo "==> user guides"
python3 tools/manual/build_manuals.py

# The Buds Core has no English edition; it is the Buds FE under another name.
echo "==> Buds Core (English, derived from Buds FE)"
python3 tools/manual/derive_buds_core_en.py

echo "==> tips"
if [[ -n "$apk" ]]; then
    python3 tools/tips/extract_tips.py "$apk"
else
    echo "    skipped: pass --apk <Galaxy Wearable APK> to extract them"
fi

echo
echo "done:"
printf '  %-8s %s guides\n' "guides" "$(find "$manuals" -name '*.json' 2>/dev/null | wc -l)"
printf '  %-8s %s\n' "tips" "$([[ -f "$tips/tips.json" ]] && echo present || echo 'not generated')"
