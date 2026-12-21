#!/usr/bin/env bash
# Desktop unit tests for the pure-Java controller core. Needs only a JDK (11+).
# Usage: tests/run_tests.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac --release 11 -d "$OUT" \
  "$ROOT"/tests/stubs/android/view/KeyEvent.java \
  "$ROOT"/overlay/app/src/main/java/com/limelight/paladin/core/*.java \
  "$ROOT"/tests/src/*.java
java -cp "$OUT" CoreTests "$ROOT/layouts"
