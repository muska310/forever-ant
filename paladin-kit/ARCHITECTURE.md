# Architecture

## Principles

- **Fork, don't rebuild.** Artemis handles pairing, decoding (H.264/HEVC/AV1), networking,
  Apollo virtual display and clipboard. Paladin Fold only adds an input surface.
- **Small upstream diff.** All logic lives in `com.limelight.paladin`. Game.java gets one
  marked block and three one-line hooks, and GameMenu.java gets one line. That keeps rebasing
  on upstream cheap, and `--uninstall` reverses it exactly.
- **Testable core.** `paladin.core` has no Android types except `KeyEvent` constants, so input
  logic is unit-tested on a desktop JVM.
- **Java 11, no new dependencies.** Upstream is pure Java 11 with no Kotlin plugin. Adding
  Kotlin would mean a new Gradle plugin and a larger diff for no functional gain at this stage.
  We can revisit this for the editor UI (Phase 2), where Jetpack Compose could justify it.

## Runtime structure

```
Game (Artemis Activity)
 ├── StreamContainer        video, top-aligned in Top Center + Fit mode
 ├── backgroundTouchView    Artemis trackpad/touch mouse (still works on the video)
 └── PaladinControllerView  added at Gravity.BOTTOM by PaladinHost
        │ MotionEvents (px)
        ▼
     ControllerEngine  ── hit test, pointer ownership, joystick sectors, trackpad drag,
        │                 ref-counted keys/mouse, toggles, releaseAll
        ▼ InputSink
     Game.keyboardEvent / mouseButtonEvent / mouseMove  ──►  Apollo
```

| Class | Package | Role |
|---|---|---|
| `InputSink` | core | Interface the engine sends to; implemented by an anonymous class in Game.java |
| `Layout`, `Theme` | core | Immutable model of a validated layout |
| `LayoutParser`, `LayoutException` | core | Map/List tree → `Layout`, reporting every problem with a JSON path |
| `KeyNames` | core | `"F5"`/`"SHIFT"`/... → `KeyEvent.KEYCODE_*` (only keys upstream translates) |
| `ControllerEngine` | core | Touch state machine, geometry (uniform fit), input bookkeeping |
| `JsonTree` | android | org.json → Map/List tree |
| `LayoutStore` | android | Loads the user file from external files dir, else the bundled asset; 1 MB cap; BOM tolerant |
| `PaladinControllerView` | android | Draws from engine state; forwards touches; releases input on focus loss, hide, resize, detach |
| `PaladinHost` | android | Adds/removes the view, sizes it (auto below video / fraction), hides in landscape |

## Input safety rules

1. Every press is reference-counted. A key goes up on the host only when no finger or toggle
   holds it.
2. A finger remembers what it pressed, so page changes never strand a key.
3. `releaseAll()` runs on: focus loss, view hidden or detached, size change, `onPause`,
   `onStop`, configuration change, `ACTION_CANCEL`, and when the last finger lifts while
   anything is still held.
4. The sink drops input when `connected` is false.
5. Ctrl+Alt+Shift combinations can't be bound (they are Artemis client shortcuts).

## Layout JSON v1

Full schema: `schema/controller-layout.v1.schema.json`. The authoritative validator is
`LayoutParser`.

```jsonc
{
  "schemaVersion": 1,               // bump on breaking changes; migrations live in the parser
  "id": "template.paladin",
  "name": "Paladin (Ret / Prot / Utility)",
  "aspect": 1.8,                    // design canvas width/height; coordinates are 0..1 of it
  "theme": "classic-red-gold",      // or {"preset": "...", "colors": {"knob": "#3986C4"}}
  "settings": { "haptics": true, "controllerArea": { "mode": "auto", "fraction": 0.5 } },
  "sharedElements": [ /* on every page: tabs, joystick, utility keys, LOOK pad */ ],
  "pages": [ { "id": "ret", "label": "I · Ret", "elements": [ /* page-only buttons */ ] } ]
}
```

Element types: `button` (`binding.keys` up to 4 key names and/or `binding.mouse`,
`behavior` momentary|toggle), `page_switch` (`target`), `joystick` (`keys.up/down/left/right`,
`deadzone`, `directions` 4|8), `trackpad` (`dragButton`, `tapButton`, `sensitivity`,
`invertY`). Common fields: `id`, `x`, `y`, `w`, `h`, `label`, `symbol`, `icon` (reserved),
`style`, `shape`, `fill`, `border`, `textColor`, `opacity`.

Versioning policy: the app reads every schema version it has ever shipped, and new optional
fields don't bump the version. A loaded file is always upgraded in memory, and the app only
writes the newest version.

## Planned structure (Phase 2+)

```
paladin/
  core/        (as now) + LayoutWriter, EditCommand (undo/redo stack), ProfileIndex
  android/     (as now) + EditorOverlay (drag/resize/snap), PropertySheet, IconStore,
               ProfileRepository (files dir + SAF import/export + backups), PostureTracker
               (androidx.window FoldingFeature: the first new dependency, Phase 3)
```

Profiles will live as one JSON file each under the app's files dir, with an index file. User
icons will be copied into app storage and referenced by name, never by external URI.
