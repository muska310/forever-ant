# Paladin Fold — starter kit v0.1

Two independent paths: an Artemis special-key import usable with the official Android app, and an experimental source overlay for an Artemis build. Neither is a replacement streaming protocol. The Windows desktop runs WoW, and Apollo streams it. No credentials, game files, or automated gameplay are included.

## A. Try the official apps first

1. Install Apollo from https://github.com/ClassicOldSong/Apollo/releases/latest on Windows. If you already run Sunshine, stop it before running Apollo; they can conflict on ports. Open https://localhost:47990 on the PC and create credentials.
2. Install the Android APK from https://github.com/ClassicOldSong/moonlight-android/releases/latest. Use only the original repo. Allow installation from the downloading app when prompted; disable that permission again afterward.
3. Connect phone and PC to the same network. Pair with the PIN. If discovery fails, add the PC's IPv4 address (Windows `ipconfig`). Allow Apollo on the private network through Windows Firewall, not public Internet. Grant mouse/keyboard permissions for the paired client in Apollo if input doesn't work.
4. Unfold the Fold, use portrait orientation, choose Display in Top Center, video Fit, custom resolution 1600x900 (or 1920x1080), 60 FPS, HEVC, 25 Mbps. Disable automatic resolution inversion if the stream is unexpectedly portrait. Menu names vary. The PC should be awake; use Ethernet if possible.
5. Start Desktop or Virtual Display. Open WoW. If it appears on the wrong monitor, move the game window to the streamed display (Windows+Shift+Left/Right), then use borderless windowed mode.
6. In Artemis settings choose **Import Custom Keys** and pick `Paladin-Artemis-Keys.json`. Export your current keys first if you have any. This is the upstream documented *special-key* JSON format, not a geometry/skin layout. During the stream, use Android Back or a side swipe to open the quick menu and enable on-screen special keys if available. Move and resize buttons using Artemis's built-in editor where available. Turn off the virtual gamepad if it overlaps the special keys. Test on Notepad before WoW.
7. Map movement, camera, and spell controls in WoW. For now use Artemis's built-in touchpad and/or a Bluetooth keyboard/controller. A virtual gamepad is not automatically WASD; if using it, configure WoW's controller support or manual input mapping as appropriate.

Special keys docs: https://github.com/ClassicOldSong/moonlight-android/wiki/Custom-Special-Keys
Quick menu docs: https://github.com/ClassicOldSong/moonlight-android/wiki/Quick-Menu

## B. Experimental custom overlay source

`PaladinPad.java` is an original Android Canvas controller inspired by the screenshot, with red/gold utility buttons, symbolic spell tiles, a WASD pad, a right-mouse camera pad, and three local pages. It routes touches through Artemis's existing keyboard/mouse methods. It does not read game state, switch in-game specs, or trigger rotations. Spell names are illustrative and depend on what your server and character actually have. Symbols are placeholders, not Blizzard spell icon files. The phone's regular Artemis session still handles video and networking.

`install_overlay.py` patches a local Artemis checkout on the `moonlight-noir` branch; it checks for known source anchors and makes a backup. It intentionally replaces the in-stream **toggle special keys** action only when top-center display is selected. Otherwise the stock special keys toggle remains. This is a source prototype, NOT a compiled APK. The container has no Android SDK/NDK and could not clone GitHub, so integration and device behavior have not been tested. Use a separate checkout; do not overwrite a working app without backing up settings. Upstream changes can require adaptation.

On a development machine with Git, Python 3 and Android Studio:

```powershell
git clone --recurse-submodules -b moonlight-noir https://github.com/ClassicOldSong/moonlight-android.git artemis-paladin
python .\install_overlay.py .\artemis-paladin
cd artemis-paladin
git diff -- app/src/main/java/com/limelight/Game.java
```

Run from the extracted kit directory, then open `artemis-paladin` in Android Studio and follow the exact SDK/NDK and build instructions in the upstream README. Choose an appropriate debug variant and build it. Do not change signing or uninstall the official app unless you understand the effect on data and pairing. Android may reject a debug build over a differently signed release; a separate application ID can be used if you know how to update all upstream application-ID-dependent settings. Keep the official build as your fallback. The modified combined project remains subject to Artemis's GPL-3.0 license if redistributed; include corresponding source and upstream notices.

Once you have a locally built test app, connect to Apollo, use portrait top-center Fit, disable built-in on-screen controls, and toggle the special-keys overlay from the quick menu. The new controller occupies the lower half. Hide it via the same menu. It also hides on activity pause/stop or configuration change; reopen after folding or returning. Test portrait geometry and input focus on your Fold before using it in a dungeon. If you lose input focus, the overlay releases held inputs; disconnect if anything sticks.

### Key map (prototype; manually bind in WoW)

| Page | Skill keys | Meaning |
|---|---|---|
| I Ret | 1–0, minus, equals | Primary action bar |
| II Prot | F1–F12 | Bind manually to a secondary action bar; these override existing target shortcuts |
| III Utility | Numpad 1–9, 0, minus, plus | Bind manually; test Num Lock behavior |

All pages: W/A/S/D joystick (bind A/D to strafe if desired), right mouse hold + movement for camera, Space jump, Tab target, Num Lock autorun, B bags, M map, Enter chat, Esc menu, F interact (custom). Page changes are only local UI changes. To switch spec, do it yourself in WoW. On page III, numpad actions and Num Lock can interact; test on your game client and change conflicting bindings if needed. If any labels don't match your actual available spells, edit the LABELS array in the Java source. The official JSON pack instead includes a single set of 12 skill shortcuts plus utility keys; it is separate from this prototype.

### Smoke test checklist

- Official streaming works and game appears at top; mouse and keyboard permissions work.
- Import JSON, check each shortcut in Notepad before playing; no key repeats after lifting finger.
- Prototype build: check that it installs and pairs, layout stays below the game, and every button sends one key down/up.
- Hold joystick and tap a spell simultaneously; release both. Drag camera while holding a movement key. Change page while holding a spell, verify original key releases. Check losing focus, folding and disconnecting while holding a key. Stop if any input gets stuck.
- Check F1–F12 and numpad binds, and adjust placeholders for your current spells.

### Away from home

After LAN works, use Tailscale on both devices, sign into the same tailnet, add the PC's Tailscale IP to Artemis. Keep Windows awake. Do not expose Apollo's web interface publicly or enable port forwarding just for this. Use 10–15 Mbps initially on mobile data. Remote play uses considerable data. Check game/server rules for third-party input tools; this prototype intentionally has no gameplay automation.
