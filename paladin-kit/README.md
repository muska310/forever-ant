# Paladin Fold v0.2

A data-driven touch controller for the lower half of a foldable, added to the
[Artemis](https://github.com/ClassicOldSong/moonlight-android) Android client (branch
`moonlight-noir`). Apollo streams World of Warcraft from your PC to the top half; this
controller sends keyboard and mouse input through Artemis's existing input path. The
streaming protocol is untouched.

The layout (buttons, keys, pages, colours, sizes) comes from a JSON file, so you change the
controller without editing Java. An in-app visual editor is the next milestone (see ROADMAP).

## Status at a glance

| Part | Status |
|---|---|
| Controller core: layout model, JSON v1 validator, touch engine | Implemented, 22 desktop unit tests pass (incl. a fuzz test for stuck keys) |
| Android view, host, layout loader | Implemented, compiles against Android API 34 with no warnings. **Not yet run on a device** |
| Upstream patch (Game.java, GameMenu.java) | Anchors verified against Artemis `moonlight-noir` @ `c5cf27f` (2026-09-09). Install, uninstall, and CRLF round-trips tested. Full Gradle build **not yet run** |
| Button icons from your own image files | Implemented, compiles; needs a device test |
| Visual editor, in-app icon picker, more themes, posture detection | Planned (ROADMAP.md) |

## What's in this folder

```
overlay/app/src/main/java/com/limelight/paladin/
  core/      pure Java, no Android types except KeyEvent constants (unit tested)
  android/   View, host and loader that run inside Artemis's Game activity
layouts/     paladin.layout.json (Ret/Prot/Utility template), blank.layout.json
schema/      controller-layout.v1.schema.json (for editors such as VS Code)
tools/       install_overlay.py, check_keys.py, preview_layout.py, make_templates.py
tests/       desktop unit tests (run_tests.sh)
docs/img/    layout previews rendered by preview_layout.py
legacy/      v0.1 kit files kept for reference
AUDIT.md  ARCHITECTURE.md  ROADMAP.md  TESTING.md  CHANGELOG.md
```

## Phase 0: build unmodified Artemis

These steps were checked against upstream commit `c5cf27f`. Upstream's build.gradle pins AGP
8.13.0, Gradle 8.13, compileSdk 36, minSdk 21, targetSdk 34, NDK `27.0.12077973` and Java 11
source.

1. Install Android Studio (current stable). In **Settings > Languages & Frameworks > Android
   SDK > SDK Tools**, tick **Show Package Details** and install **NDK (Side by side)
   27.0.12077973**, **CMake** and **Android SDK Platform 36**.
2. Clone your fork, or upstream, with the submodule:
   ```powershell
   git clone --recurse-submodules -b moonlight-noir https://github.com/ClassicOldSong/moonlight-android.git C:\dev\artemis-paladin
   cd C:\dev\artemis-paladin
   git switch -c paladin-fold
   ```
   If you cloned without `--recurse-submodules`, run `git submodule update --init --recursive`.
   Without it the native build fails because `moonlight-common-c` is missing.
3. Upstream's README asks for `ndk.dir` in `local.properties`. Android Studio writes
   `sdk.dir` itself, and because `ndkVersion` is pinned, the side-by-side NDK from step 1 is
   normally found. Add `ndk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk\\ndk\\27.0.12077973`
   only if Gradle reports that it cannot find the NDK.
4. Open the folder in Android Studio and let Gradle sync. In **Build Variants**, choose
   **nonRoot_gameDebug**. From a terminal:
   ```powershell
   .\gradlew.bat assembleNonRoot_gameDebug
   ```
5. Install the APK on the Fold with USB debugging enabled:
   ```powershell
   adb install -r app\build\outputs\apk\nonRoot_game\debug\<apk name>.apk
   ```
   The debug build's package is `com.limelight.noirdebug`, and the official release is
   `com.limelight.noir`. **They install side by side**, so your official Artemis stays as the
   fallback with its own pairing.
6. Pair it with Apollo and stream once, unmodified. Commit nothing yet. If this fails, send me
   the first error in the Build output.

## Phase 1: add the controller

```powershell
python C:\path\to\paladin-fold\tools\install_overlay.py C:\dev\artemis-paladin --dry-run
python C:\path\to\paladin-fold\tools\install_overlay.py C:\dev\artemis-paladin
python C:\path\to\paladin-fold\tools\check_keys.py C:\dev\artemis-paladin
git -C C:\dev\artemis-paladin status
git -C C:\dev\artemis-paladin add -A
git -C C:\dev\artemis-paladin commit -m "Add Paladin Fold lower-screen controller v0.2"
```

`--uninstall` removes everything the installer added. The installer stops without writing
anything if any upstream anchor has changed.

Rebuild (step 4), reinstall (step 5), then on the phone:

1. In Artemis's stream settings, enable **Display in Top Center**, set video scaling to
   **Fit**, and use portrait on the unfolded Fold. Use a 16:9 resolution such as 1920x1080.
2. Start the stream, open the game menu (Back, or the floating button), choose
   **Advanced Menu > Paladin controller**. Choose the same item again to hide it.
3. Run the smoke test in TESTING.md in Notepad on the PC before you play.

## Changing the layout without rebuilding

The controller reads `Android/data/com.limelight.noirdebug/files/paladin/active.layout.json`
when it exists, and otherwise the built-in template. It reloads the file each time you show
the controller.

```powershell
adb shell mkdir -p /sdcard/Android/data/com.limelight.noirdebug/files/paladin
adb push my.layout.json /sdcard/Android/data/com.limelight.noirdebug/files/paladin/active.layout.json
```

Buttons can show your own icons: put PNG/JPG/WebP files in `.../files/paladin/icons/` and
set `"icon": "name.png"` on a button. Icons keep their aspect ratio and fit inside the button,
and the button's label becomes a caption across the bottom. No game art ships with the app.

If the file is invalid, a toast names the first problem, `adb logcat -s PaladinFold` lists them
all, and the built-in layout is used. To preview a layout on the PC first:
`python tools/preview_layout.py my.layout.json --page ret --icons icons --out preview.png`.

## WoW keybindings the template expects

| Page | Buttons | Keys |
|---|---|---|
| I Ret | 12 abilities | `1`-`0`, `-`, `=` (WoW's default main action bar) |
| II Prot | 12 abilities | `Ctrl+1` ... `Ctrl+=`: bind these in WoW to a second bar |
| III Utility | 12 abilities | `Alt+1` ... `Alt+=`: bind these to a third bar |
| all pages | joystick, utility keys | W A S D, Space, Tab, Num Lock (autorun), B, M, Enter, Esc, F (Interact: bind it in WoW, or change the button) |
| all pages | LOOK pad | holds the right mouse button while you drag |

Check **Key Bindings** in WoW for existing uses of `Ctrl`/`Alt` + number on your client and
rebind conflicts. `Ctrl+Alt+Shift` + a key is rejected by the validator, because Artemis uses
those combinations to quit or release input.

Page tabs only change which buttons are shown. They don't change your spec in game.

## Rules this project follows

No gameplay automation: one touch sends one input and nothing is chained or timed. No
Blizzard art is bundled. Apollo stays on your LAN or tailnet, never port-forwarded.
Artemis is GPL-3.0, so if you distribute a build, publish the full source with upstream
notices.
