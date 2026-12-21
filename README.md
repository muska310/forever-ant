# Forever Ant

Play World of Warcraft streamed from your own PC to an Android phone, with a touch controller
made for it. It's built for the Galaxy Z Fold (game on the top half, controller on the bottom),
and it works on other phones too.

Forever Ant is [Artemis](https://github.com/ClassicOldSong/moonlight-android) (a Moonlight
streaming app) plus an added controller. The streaming itself is unchanged.

![Controller preview]
<img width="1680" height="901" alt="image" src="https://github.com/user-attachments/assets/2945d919-637c-4ec4-8572-9837f51b47f4" />

## What you get

- **Touch controller:** ability buttons on pages you swap between, a WASD joystick, a LOOK pad
  (drag to turn the camera, two-finger pinch to zoom), and buttons for Jump, Target, Map and more.
- **In-app editor:** hold the faint ✎ in the controller's top-right corner. You can move, resize,
  add or delete buttons and remap their keys (Ctrl/Shift/Alt + any key), labels and icons.
- **Chat box:** the Chat button opens the phone keyboard, and Send types your message into WoW chat.
- **Upright or sideways:** the controller sits in the space below the game.

One tap is always one key press. There are no macros, timers or automation.

## What you need

- A Windows PC that runs WoW, with **[Apollo](https://github.com/ClassicOldSong/Apollo/releases)**
  installed (it's free; it sends the game to your phone).
- An Android phone (Android 5 or newer; arm64, which is any modern phone).
- Your phone and PC on the same home network. A wired (Ethernet) PC gives the smoothest stream.

## Install

1. **On the PC:** install Apollo, then open https://localhost:47990 and create a username and password.
2. **On the phone:** download `ForeverAnt.apk` from the
   [latest release](../../releases/latest) and open it. Android will ask you to allow installs
   from your browser or file app; allow it.
3. Open **Forever Ant**. Your PC should appear; tap it. It shows a PIN: type that PIN on the
   PC at https://localhost:47990 (the **PIN** page).
4. Recommended settings (⚙ in Forever Ant): 1920x1080, 60 FPS, HEVC/H.265, about 20 Mbps,
   **Video Scale Mode: Fit**, **Display in Top Center: on**.
5. Tap your PC, then **Desktop** (or a game you added in Apollo). Once the stream is up, open the
   menu (the floating button) and choose **Advanced Menu > Paladin controller**.

### Start WoW with one tap (optional)

In Apollo's web page (https://localhost:47990 → **Applications** → **Add New**), add an app with
the command:

```
"C:\Program Files (x86)\Battle.net\Battle.net.exe" --exec="launch WoW"
```

Use `WoW` for retail, `WoWC` for Classic or `WoWF` for the Forever version (capitals matter).
Battle.net must be signed in. In Forever Ant, long-press the app and choose
**Create shortcut** to get a home-screen button.

## Pick your class

Open the editor (hold ✎), tap **Layouts → Start from a class template** and pick your class:
Warrior, Paladin, Hunter, Rogue, Priest, Shaman, Mage, Warlock or Druid. Each starter has a
**Rotation** page (keys 1-0, -, =) and a **Utility** page (Shift+1 to Shift+=), labelled with that
class's usual spells. Tap **Save** to use it. **Layouts → Save a copy** keeps several setups
(one per character or spec) that you can switch between later.

## Your keybinds

The starter layout sends ordinary keys (1-9, 0, -, Ctrl+1 and so on). Either bind those in WoW, or
open the editor and change each button to whatever your bars already use. A blank layout is in
[`paladin-kit/layouts`](paladin-kit/layouts).

## Updating

Install the new APK over the old one; your settings and layout are kept.

## For developers

- The controller's source lives in [`paladin-kit/`](paladin-kit/) (`overlay/` is the source of
  truth; `tools/install_overlay.py` copies it into the app). See
  [`paladin-kit/README.md`](paladin-kit/README.md), `ARCHITECTURE.md` and `TESTING.md`.
- Build: JDK 17, Android SDK 36, NDK 27.0.12077973, then `gradlew assembleNonRoot_gameDebug`.
  Use the `arm64-v8a` APK.
- Original Artemis README: [README-artemis.md](README-artemis.md).

## Credits and license

Built on [Artemis](https://github.com/ClassicOldSong/moonlight-android) by ClassicOldSong, which
is based on [Moonlight](https://github.com/moonlight-stream/moonlight-android). Licensed under
the **GPL-3.0** (see [LICENSE.txt](LICENSE.txt)); all changes are published here.

Not affiliated with or endorsed by Blizzard Entertainment. World of Warcraft is a trademark of
Blizzard Entertainment, Inc. No game art is included.
