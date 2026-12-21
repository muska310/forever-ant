# Testing

## What has been verified (2026-12-19)

| Check | How | Result |
|---|---|---|
| Core unit tests: parsing, validation, viewport, buttons, combos, ref counting, page change while held, joystick 8/4-way + deadzone, trackpad drag/tap, toggles, releaseAll, single-finger stick, 300-round random fuzz for stuck/double keys | `tests/run_tests.sh` (JDK 11+) | 22/22 pass (adds icon-name validation) |
| Tests catch real bugs | Mutation: removed the ref-count guard | 2 tests fail as expected |
| Android classes compile | `javac --release 11 -Xlint:all` against Android API 34 `android.jar` | 0 errors, 0 warnings |
| Game.java hook block compiles | Inserted into a skeleton with upstream's exact member signatures | Compiles |
| Patch anchors | `install_overlay.py` on Artemis `moonlight-noir` @ `c5cf27f` | All found exactly once |
| Uninstall | install → uninstall → `git status` | Byte-identical, clean tree |
| Line endings | Same, with CRLF files | All 4,425 lines stay CRLF; byte-identical after uninstall |
| Key coverage | `tools/check_keys.py` | All 44 allowed keys translated by Artemis |
| Templates | JSON Schema (Draft 2020-12) + `LayoutParser` + overlap check | Valid, no overlaps |

## Not verified yet

- Full Gradle build of the patched Artemis project (no Android SDK in my environment).
- Anything on a device: rendering, touch, haptics, auto split, fold/unfold, Apollo input.
- `JsonTree` / `LayoutStore` at runtime (org.json only runs on Android).

## Device smoke test (do this before WoW)

On the PC, open Notepad and a keyboard-tester web page you trust, so you can watch keys go
down and up.

1. Settings: Top Center on, Fit, 1920x1080, portrait, unfolded. Start the stream and choose
   Advanced Menu > Paladin controller.
2. **Layout:** the pad sits directly under the video with no overlap or gap, the joystick is
   round, and labels are readable.
3. **Each button** types its key exactly once, with no repeats after you lift your finger.
4. **Combos:** on page II, a button gives Ctrl+1 (the tester shows Ctrl and 1, released in
   reverse order).
5. **Hold + move:** hold the joystick up, tap a spell, release both, and confirm nothing stays held.
6. **Page change while held:** hold a page I button, tap tab II, lift, and check the key releases.
7. **LOOK:** a tap does nothing, and a drag holds right mouse and moves the cursor/camera.
8. **Interruptions:** while holding W, pull down the notification shade, press Home, fold the
   phone, and rotate. After each one, W must be released.
9. **Icons:** every icon shows, none are stretched, and a pressed icon gets a highlight.
10. **Toggle off/on:** the controller hides and reappears. Push a broken layout file and you
   should see a toast plus the default layout.
11. **Disconnect** while holding a key: nothing should stay stuck on the PC.

If anything sticks, end the stream (that releases everything on the host) and send me
`adb logcat -d -s PaladinFold` with the step number.

## Remote check (after LAN works)

Install Tailscale on the PC and the phone with the same tailnet, add the PC by its Tailscale IP
in Artemis, and start at 10-15 Mbps on mobile data. Don't port-forward Apollo.
