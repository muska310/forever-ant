#!/usr/bin/env python3
"""Regenerate tests/stubs/android/view/KeyEvent.java from the constants KeyNames.java uses.
Values are arbitrary but distinct (with gaps for ranges); the real values come from the SDK."""
import re
from pathlib import Path
ROOT = Path(__file__).resolve().parent.parent
src = (ROOT / "overlay/app/src/main/java/com/limelight/paladin/core/KeyNames.java").read_text(encoding="utf-8")
names = sorted(set(re.findall(r"KeyEvent\.(KEYCODE_[A-Z0-9_]+)", src)))
gap = {"KEYCODE_A": 26, "KEYCODE_0": 10, "KEYCODE_NUMPAD_0": 10, "KEYCODE_F1": 12}
lines, v = [], 1000
for n in names:
    lines.append(f"    public static final int {n} = {v};")
    v += gap.get(n, 1) + 1
(ROOT / "tests/stubs/android/view/KeyEvent.java").write_text(
    "package android.view;\n\n/** Desktop test stub: distinct values only; real values come from the Android SDK. */\n"
    "public class KeyEvent {\n" + "\n".join(lines) + "\n}\n", encoding="utf-8")
print(f"{len(names)} constants")
