#!/usr/bin/env python3
"""Extract Samsung's "Tips and user manual" copy from the Galaxy Wearable APK.

The official app ships the tips as string resources (English + pt-BR) rather
than downloading them, so the exact wording can be lifted verbatim with aapt2.
The tip *list* below is the curation step: which resources make up each tip and
which models it applies to.

Run with the APK as the first argument; writes app/src/main/assets/tips/tips.json.
"""
from __future__ import annotations

import json
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parents[1] / "app/src/main/assets/tips"
AAPT2 = Path.home() / "Android/Sdk/build-tools/37.0.0/aapt2"

# id, icon, models (empty = every model), feature gate, title key, body keys,
# and an optional note key list shown as a hint.
TIPS = [
    ("pairing", "bluetooth", [], None, "tips_pairing_title",
     ["tips_pairing_desc_1", "tips_pairing_desc_2"]),
    ("fit", "accessibility", [], None, "tips_check_your_earbud_fit",
     ["tips_how_to_wear_desc1", "tips_how_to_wear_desc2", "tips_try_adjusting_your_earbuds"]),
    ("gestures_pinch", "touch_app",
     ["Buds3", "Buds3Pro", "Buds3Fe", "Buds4", "Buds4Pro"], None,
     "tips_control_your_earbuds_with_gestures_title",
     ["tips_pinch_and_swiping_gestures", "tips_pinch_lower_part_stem",
      "tips_swipe_to_control_volume"]),
    ("gestures_tap", "touch_app",
     ["Buds", "BudsPlus", "BudsLive", "BudsPro", "Buds2", "BudsCore", "Buds2Pro", "BudsFe"],
     None, "tips_double_tap",
     ["tips_single_tap", "tips_double_tap", "tips_triple_tap", "tips_touch_hold",
      "tips_turn_on_touch_controls_in_settings"]),
    ("charging_phone", "battery_charging_full", [], None, "tips_charging_with_your_phone",
     ["tips_charging_with_your_phone_desc_1", "tips_charging_with_your_phone_desc_2",
      "tips_charging_with_your_phone_desc_3"]),
    ("case_battery", "battery_full", [], None, "tips_case_battery_title",
     ["tips_case_battery_desc"]),
    ("adaptive_anc", "noise_control_off",
     ["Buds2Pro", "Buds3Pro", "Buds4Pro", "Buds3Fe"], None,
     "tips_adaptive_noise_control_title", ["tips_adaptive_noise_control_content"]),
    ("quick_control", "tune", [], None, "tips_quick_control_for_your_earbuds_title",
     ["tips_list_quick_control_for_your_earbuds_desc"]),
    ("audio_360", "surround_sound",
     ["Buds2Pro", "Buds3", "Buds3Pro", "Buds4", "Buds4Pro"], None,
     "tips_360_audio_recording", ["tips_360_audio_recording_desc"]),
    ("healthy_use", "health_and_safety", [], None, "tips_healthy_earbud_use",
     ["tips_healthy_earbud_use_desc_1", "tips_healthy_earbud_use_desc_2"]),
    ("widget", "widgets", [], None, "tips_add_widget", ["tips_add_widget_desc"]),
]

LANGS = {"en": "", "pt": "pt-rBR"}
RES_RE = re.compile(r"\s+resource 0x[0-9a-f]+ string/(\S+)")
VAL_RE = re.compile(r'\s+\(([^)]*)\) ?"(.*)"$')


def dump_strings(apk: Path) -> dict[str, dict[str, str]]:
    text = subprocess.run(
        [str(AAPT2), "dump", "resources", str(apk)],
        check=True, capture_output=True, text=True,
    ).stdout
    out: dict[str, dict[str, str]] = {}
    lines = text.split("\n")
    i = 0
    while i < len(lines):
        m = RES_RE.match(lines[i])
        if not m:
            i += 1
            continue
        name, values, j = m.group(1), {}, i + 1
        while j < len(lines):
            vm = VAL_RE.match(lines[j])
            if not vm:
                break
            values.setdefault(vm.group(1), vm.group(2))
            j += 1
        out[name] = values
        i = j
    return out


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print("usage: extract_tips.py <apk>", file=sys.stderr)
        return 2
    strings = dump_strings(Path(argv[1]))

    def pick(key: str, lang: str) -> str:
        values = strings.get(key)
        if not values:
            raise KeyError(f"missing string {key}")
        value = values.get(LANGS[lang]) or values.get("")
        if not value:
            raise KeyError(f"{key} has no {lang} value")
        return re.sub(r"\s+", " ", value).strip()

    tips = []
    for tid, icon, models, feature, title_key, body_keys in TIPS:
        entry = {
            "id": tid,
            "icon": icon,
            "models": models,
            "title": {lang: pick(title_key, lang) for lang in LANGS},
            "body": {lang: [pick(k, lang) for k in body_keys] for lang in LANGS},
        }
        if feature:
            entry["feature"] = feature
        tips.append(entry)

    ASSETS.mkdir(parents=True, exist_ok=True)
    dest = ASSETS / "tips.json"
    dest.write_text(
        json.dumps({"tips": tips}, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(f"wrote {dest} ({len(tips)} tips)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
