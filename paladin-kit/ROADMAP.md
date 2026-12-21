# Roadmap and backlog

Status key: **Done** (implemented and tested as described in TESTING.md) · **Code** (written
and compiled, needs a device test) · **Next** · **Planned**

## Milestones

| Phase | Goal | State |
|---|---|---|
| 0 | Audit kit, verify upstream, build unmodified Artemis | Audit and verification done. **Your local build is pending** |
| 1 | Lower-screen controller driven by JSON, validated on a Fold 7 | Code done. Device validation pending |
| 2 | In-app visual editor, profiles, import/export | Next |
| 3 | Icons, themes, posture detection, more templates | Planned |
| 4 | Performance, battery, fold/rotation/remote testing | Planned |
| 5 | Release APK, docs, maintainable repo | Planned |

## Prioritized backlog

P0 = blocks using it at all, P1 = core to the brief, P2 = important, P3 = nice to have.

| ID | Pri | Item | State |
|---|---|---|---|
| B-01 | P0 | Build unmodified Artemis on your PC; install side by side; stream | Next (you) |
| B-02 | P0 | Install overlay, build, run the TESTING.md device smoke test | Next (you) |
| B-03 | P0 | Fix whatever B-02 finds (send `adb logcat -s PaladinFold` + build errors) | Next |
| B-04 | P1 | JSON layout v1, validator, ref-counted engine, release safety | Done |
| B-05 | P1 | Auto split below video; landscape hide | Code |
| B-06 | P1 | Separate menu entry (no hijack of stock keyboard overlay) | Code |
| B-07 | P1 | Fork repo on GitHub, `paladin-fold` branch, CI running `tests/run_tests.sh` | Next |
| B-08 | P1 | Auto-show controller on stream start when Top Center is on (setting) | Next |
| B-09 | P1 | Editor mode: select, drag, resize, snap to grid, lock | Code (lock not done). Hold the pencil, top-right |
| B-10 | P1 | Property sheet: label, keys (key picker with modifiers), behavior, colours, opacity, shape | Code (colours/opacity not done) |
| B-11 | P1 | Add / duplicate / delete elements; undo/redo command stack | Code (undo only) |
| B-12 | P1 | LayoutWriter (serialize v1) + atomic save + automatic backups | Code (JsonWriter, paladin/backups/, keeps 10) |
| B-13 | P1 | Profiles: list, create, duplicate, rename, delete, switch | Planned |
| B-14 | P1 | Import/export via Storage Access Framework (share sheet) | Planned |
| B-15 | P1 | Input test screen (shows each key down/up without streaming) | Planned |
| B-16 | P2 | Icons: draw from app folder (Code) · in-app picker that copies images in (Planned) | Partly code |
| B-17 | P2 | Themes: Forsaken, Horde, Alliance, Minimalist + custom editor | Planned |
| B-18 | P2 | Posture detection with androidx.window (flex mode) and adjustable split slider | Planned |
| B-19 | P2 | Templates: Holy Paladin, General utility (Ret/Prot/Blank exist) | Planned |
| B-20 | P2 | Joystick sensitivity curve; optional virtual-gamepad stick mode | Planned |
| B-21 | P2 | Mouse-click buttons, scroll-wheel element | Planned |
| B-22 | P2 | Folded cover-screen layout (separate profile per screen) | Planned |
| B-23 | P3 | Read-only import of WoW keybindings (`bindings-cache.wtf`) to pre-fill labels/keys | Planned, needs research on file format and terms |
| B-24 | P3 | Setup wizard (pairing, quality presets, connection test) built on Artemis screens | Planned |
| B-25 | P3 | Optional Kotlin/Compose for editor UI: decide at B-09 | Planned |

## Out of scope (by design)

Bots, rotations, timed or chained inputs, automatic casting, anti-cheat bypass, unattended
play, bundled Blizzard artwork, and exposing Apollo to the public internet.
