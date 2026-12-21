# Changelog

## Unreleased (2026-12-19)

- First Gradle build and device run on a Galaxy Z Fold 7: builds cleanly, controller works.
- Landscape: the controller no longer hides. It fills the space below the video; if there is
  none, it is drawn see-through (70%) over the bottom of the game.
- Chat box: a button with `"binding": {"action": "keyboard"}` opens a text bar with the phone
  keyboard. Send types Enter, the message (as Unicode text), Enter. Nothing is sent while
  typing. Pickable in the editor's key list as "Chat box". The Chat buttons in both layouts use it.
- In-app layout editor: hold the pencil button (top-right of the controller) to edit. Tap to
  select, drag to move, drag the corner to resize, tap again to change label, keys (Ctrl/Shift/Alt
  + key), icon, style, shape and behaviour. Add, Copy, Delete, Undo, page switching. Save
  validates, backs up the old file to paladin/backups/ and reloads. Editing sends no input.
- New core classes LayoutDocument and JsonWriter, 6 new desktop tests (28 total).
- install-to-phone.ps1 copies the layout with run-as: on this phone, files adb pushes straight
  into Android/data are invisible to the app.

## v0.2.1 (2026-12-19)

Added
- Button icons: `"icon": "file.png"` loads from `Android/data/<pkg>/files/paladin/icons/`,
  downsampled to 256 px max, aspect-fit with a caption band, pressed overlay.
- Validator only accepts bare icon file names (png/jpg/jpeg/webp), so a layout can't read
  outside the icon folder. New unit test (22 total).
- `preview_layout.py --icons` renders icons.

## v0.2.0 (2026-12-19)

Added
- Data-driven controller: layout JSON schema v1, validator with full error list, JSON Schema file.
- `ControllerEngine`: uniform geometry, multi-touch ownership, reference-counted keys and
  mouse buttons, up-to-4-key bindings (modifiers first), toggle buttons, 8/4-way joystick
  with deadzone, LOOK trackpad with touch slop and optional tap button.
- `PaladinHost`: "auto" split below the video, fixed-fraction fallback, landscape hide.
- Layout reload from `Android/data/<pkg>/files/paladin/active.layout.json` with fallback.
- Templates: Paladin (Ret / Prot / Utility pages) and Blank.
- Tools: reversible installer (`--dry-run`, `--uninstall`, CRLF-safe), key coverage check,
  desktop layout preview, template generator. 21 desktop unit tests.

Changed
- Controller opens from Advanced Menu > Paladin controller instead of replacing the stock
  keyboard-overlay toggle.
- Page II/III default keys are now Ctrl+ and Alt+ number row (were F1-F12 and numpad).

Removed
- Hard-coded `PaladinPad.java` (kept in `legacy/`).

## v0.1.0

Starter kit: Artemis special-key JSON, hard-coded overlay prototype, installer.
