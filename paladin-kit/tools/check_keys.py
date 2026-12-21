#!/usr/bin/env python3
"""Check that every key in KeyNames.java is translated by Artemis's KeyboardTranslator.

Usage: python check_keys.py <artemis-repo>
Exit code 1 lists keys that would be silently dropped by the host connection.
"""
import re
import sys
from pathlib import Path

KIT = Path(__file__).resolve().parent.parent
KEYNAMES = KIT / "overlay/app/src/main/java/com/limelight/paladin/core/KeyNames.java"
TRANSLATOR = "app/src/main/java/com/limelight/binding/input/KeyboardTranslator.java"
# Handled by range checks in KeyboardTranslator.translate()
RANGES = {"KEYCODE_0", "KEYCODE_A", "KEYCODE_NUMPAD_0", "KEYCODE_F1"}


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    translator = (Path(sys.argv[1]) / TRANSLATOR).read_text(encoding="utf-8")
    used = sorted(set(re.findall(r"KeyEvent\.(KEYCODE_[A-Z0-9_]+)", KEYNAMES.read_text(encoding="utf-8"))))
    handled = set(re.findall(r"case\s+KeyEvent\.(KEYCODE_[A-Z0-9_]+)\s*:", translator))
    missing = [k for k in used if k not in handled and k not in RANGES]
    for k in RANGES:
        if k not in translator:
            missing.append(k + " (range check not found)")
    if missing:
        print("Not translated by Artemis:", ", ".join(missing))
        return 1
    print(f"OK: all {len(used)} key codes used by KeyNames are translated by Artemis.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
