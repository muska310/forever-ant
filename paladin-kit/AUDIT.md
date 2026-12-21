# Audit of starter kit v0.1

Reviewed 2026-12-19 against Artemis `moonlight-noir` @ `c5cf27f` (merged 2026-09-09).
Every finding about upstream was checked in that source, not inferred.

## Summary

The v0.1 overlay was a reasonable proof of concept, and its patch anchors all still match
upstream. It could not meet the project goal, though, because the whole controller was
hard-coded in one Java file. v0.2 keeps its useful ideas (lower-half overlay, reuse of
Artemis input methods, release-on-focus-loss) and replaces the rest with a data-driven design.

## Path A: `Paladin-Artemis-Keys.json` (official app import)

| Finding | Severity |
|---|---|
| The format is valid. Upstream `GameMenu` parses `{"data":[{"id","name","keys":[...]}]}` with Gson and accepts `VK_*` names (looked up by reflection in `KeyMapper`) or `0x..` hex. All 24 entries resolve. | OK |
| **Imported keys show up as entries in the quick menu's "Send keys" list, not as on-screen buttons.** Each press means opening the menu, tapping an entry, and getting a one-shot key tap. That suits Bags or Map, but it is unusable for combat or held keys. The kit README implies they become on-screen special keys. | High (expectations) |
| Kept in `legacy/` as a fallback for the official app. | — |

## Path B: `PaladinPad.java` + `install_overlay.py`

| # | Finding | Severity | v0.2 resolution |
|---|---|---|---|
| 1 | Layout, keys, labels and colours are compile-time constants. The user would have to edit Java for any change, which the brief rules out. | High | JSON layout v1 with validator, reloaded on each show |
| 2 | It hijacks `toggleKeyboardController()` whenever Top Center is on, so the stock keyboard-buttons overlay is unreachable in that mode. | Medium | Separate **Advanced Menu > Paladin controller** entry |
| 3 | Non-uniform scale (`c.scale(w/340, h/214)`) makes circles ovals and stretches text on other aspect ratios. | Medium | Uniform fit with letterboxing |
| 4 | The pad is always exactly half the screen. On a 16:9 stream, Fit mode can leave the video taller or shorter than half, so the pad either covers the bottom of the game or leaves a gap. | Medium | "auto" mode sizes the pad to the space below `StreamContainer` (upstream measures it to the video aspect in Fit mode) |
| 5 | The joystick uses independent axis thresholds at a fixed 12/33 of the radius, so slightly-off straight pushes trigger diagonals. Deadzone and direction count are fixed. | Low | Angle-sector 8-way or 4-way, configurable deadzone |
| 6 | The LOOK pad presses right mouse on touch-down, so every accidental tap is a right-click (in WoW that interacts or attacks the target under the cursor). | Medium | Right button only after the drag passes touch slop. Tap action is configurable and defaults to none |
| 7 | Page III uses numpad keys while Autorun sends Num Lock. Num Lock toggles the host's Num Lock state, which can turn numpad keys into navigation keys when the host injects scan codes. | Medium | Template uses `Alt+1..=` for page III. Num Lock is only used for autorun |
| 8 | Page II's F1-F12 collide with WoW's default target-self/party keys (the README notes this). | Low | Template uses `Ctrl+1..=` |
| 9 | No modifier support, although upstream `keyboardEvent` does track Ctrl/Shift/Alt in `handleSpecialKeys` and sends the modifier flags. | Medium | Bindings take up to 4 keys, modifiers pressed first and released last |
| 10 | Ctrl+Alt+Shift+Q/Z/C are Artemis client shortcuts (quit stream, toggle grab, toggle cursor). Nothing would stop a user binding one. | Medium | Validator rejects Ctrl+Alt+Shift bindings |
| 11 | The installer injects code that uses `FrameLayout`, `Gravity`, `Toast` and `Configuration` without checking imports. Checked: all four are already imported upstream, so this happened to be fine. | Info | New installer requires the imports it relies on |
| 12 | The installer reads and writes text with platform newline translation. On Windows that can rewrite every line ending and make `git diff` unreadable. | Low | Original line endings preserved (tested with CRLF) |
| 13 | The kit README warns that a debug build may conflict with the official app's signature. Upstream gives the debug build type `applicationIdSuffix ".noirdebug"`, so it installs next to the official `com.limelight.noir`. | Info | Documented |
| 14 | The kit hides the pad on `onPause` and `onConfigurationChanged`, which includes routine events such as multi-window changes. | Low | Pause releases input, stop hides, configuration change re-measures |
| 15 | Reference counting, releasing the original binding after a page change, and release on focus loss were all done correctly. | Good | Kept and covered by unit tests |

## Upstream integration points (verified)

| Need | Upstream member (Game.java unless noted) |
|---|---|
| Send a key (Android key code, translated to a Windows VK) | `public void keyboardEvent(boolean buttonDown, short keyCode)` → `KeyboardTranslator.translate` → `conn.sendKeyboardInput` |
| Modifier tracking | `handleSpecialKeys()` updates `modifierFlags`; `getModifierState()` |
| Mouse button / relative move | `mouseButtonEvent(int, boolean)` with `EvdevListener.BUTTON_*`; `mouseMove(int, int)` → `conn.sendMouseMove(short, short)` |
| Container to add the view to | `private ViewParent rootView` (= `streamContainer.getParent()`, a FrameLayout) |
| Video bounds | `private StreamContainer streamContainer`, measured to the video aspect in Fit mode (`StreamContainer.onMeasure`) |
| Top-center option | `prefConfig.alignDisplayTopCenter` (sets `Gravity.TOP` on the stream) |
| Menu entry | `GameMenu.showAdvancedMenu()`, next to `game_menu_toggle_keyboard_model` |
| Lifecycle | `onPause()`, `onStop()` (already hides stock overlays), `onConfigurationChanged()` |
| Connection state | `public boolean connected` |
| Key coverage | `KeyboardTranslator.translate()`. `tools/check_keys.py` verifies every key the layout format allows (it caught `NUMPAD_ENTER`, which is not translated and was removed) |
