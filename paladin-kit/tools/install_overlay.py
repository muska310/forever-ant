#!/usr/bin/env python3
"""Install or remove the Paladin Fold controller in a local Artemis checkout.

Usage:
    python install_overlay.py <artemis-repo>              # install
    python install_overlay.py <artemis-repo> --dry-run    # show what would change
    python install_overlay.py <artemis-repo> --uninstall  # remove everything it added

What it does:
  * copies overlay/app/... (Java sources + default layout asset) into the checkout
  * adds small, marked hooks to Game.java and GameMenu.java

Every anchor must appear exactly once or nothing is written, so an upstream change can
never cause a silent mis-patch. Patched lines carry a "PaladinFold" marker, which is how
--uninstall finds them. Line endings of the original files are preserved.
No network access, no shell commands.
"""
from __future__ import annotations

import argparse
import shutil
import sys
from pathlib import Path

KIT = Path(__file__).resolve().parent.parent
OVERLAY = KIT / "overlay"
LAYOUT_SRC = KIT / "layouts" / "paladin.layout.json"
ASSET_REL = Path("app/src/main/assets/paladin/default.layout.json")
CLASS_DIR = KIT / "layouts" / "classes"
TEMPLATES_REL = Path("app/src/main/assets/paladin/templates")
GAME_REL = Path("app/src/main/java/com/limelight/Game.java")
MENU_REL = Path("app/src/main/java/com/limelight/GameMenu.java")
MARK = "PaladinFold"

GAME_BLOCK = """    // >>> PaladinFold: lower-screen controller (see paladin-fold README)
    private com.limelight.paladin.android.PaladinHost paladinHost;

    private com.limelight.paladin.android.PaladinHost paladinHost() {
        if (paladinHost == null) {
            paladinHost = new com.limelight.paladin.android.PaladinHost(this, new com.limelight.paladin.core.InputSink() {
                @Override
                public void key(int androidKeyCode, boolean down) {
                    if (connected) Game.this.keyboardEvent(down, (short) androidKeyCode);
                }

                @Override
                public void mouseButton(int button, boolean down) {
                    if (!connected) return;
                    switch (button) {
                        case com.limelight.paladin.core.InputSink.MOUSE_LEFT:
                            Game.this.mouseButtonEvent(EvdevListener.BUTTON_LEFT, down);
                            break;
                        case com.limelight.paladin.core.InputSink.MOUSE_RIGHT:
                            Game.this.mouseButtonEvent(EvdevListener.BUTTON_RIGHT, down);
                            break;
                        case com.limelight.paladin.core.InputSink.MOUSE_MIDDLE:
                            Game.this.mouseButtonEvent(EvdevListener.BUTTON_MIDDLE, down);
                            break;
                        default:
                            break;
                    }
                }

                @Override
                public void mouseMove(int dx, int dy) {
                    if (connected) Game.this.mouseMove(dx, dy);
                }

                @Override
                public void scroll(int notches) {
                    if (connected) Game.this.mouseVScroll((byte) Math.max(-127, Math.min(127, notches)));
                }

                @Override
                public void text(String s) {
                    if (connected) Game.this.enqueueCommitText(s);
                }
            });
        }
        return paladinHost;
    }

    public void togglePaladinPad() {
        if (paladinHost != null && paladinHost.isShowing()) {
            paladinHost.hide();
            return;
        }
        if (!connected || !(rootView instanceof FrameLayout)) {
            Toast.makeText(this, "Paladin controller: start a stream first", Toast.LENGTH_SHORT).show();
            return;
        }
        // The stock on-screen controls would sit on top of / under the pad.
        if (virtualController != null) virtualController.hide();
        if (keyBoardController != null) keyBoardController.hide();
        if (keyBoardLayoutController != null) keyBoardLayoutController.hide();
        paladinHost().show((FrameLayout) rootView, streamContainer);
    }

    private void hidePaladinPad() {
        if (paladinHost != null) paladinHost.hide();
    }
    // <<< PaladinFold

"""

# (file, anchor, text inserted after the anchor line's opening brace)
GAME_HOOKS = [
    ("protected void onPause() {",
     "\n        if (paladinHost != null) paladinHost.releaseAll(); // PaladinFold"),
    ("protected void onStop() {",
     "\n        hidePaladinPad(); // PaladinFold"),
    ("public void onConfigurationChanged(Configuration newConfig) {",
     "\n        if (paladinHost != null) paladinHost.onConfigurationChanged(); // PaladinFold"),
]
GAME_BLOCK_ANCHOR = "    public void toggleKeyboardController(){"
GAME_REQUIRED = [  # members the block uses; all verified in upstream on 2026-12-19
    "public void keyboardEvent(boolean buttonDown, short keyCode)",
    "public void mouseButtonEvent(int buttonId, boolean down)",
    "public void mouseMove(int deltaX, int deltaY)",
    "private void enqueueCommitText(String text)",
    "public void mouseVScroll(byte amount)",
    "private ViewParent rootView;",
    "private StreamContainer streamContainer;",
    "public boolean connected",
    "private VirtualController virtualController;",
    "private KeyBoardController keyBoardController;",
    "private KeyBoardLayoutController keyBoardLayoutController;",
    "import android.widget.FrameLayout;",
    "import android.widget.Toast;",
    "EvdevListener.BUTTON_RIGHT",
]
MENU_ANCHOR = "options.add(new MenuOption(getString(R.string.game_menu_toggle_keyboard_model), true, game::toggleKeyboardController));"
MENU_LINE = 'options.add(new MenuOption("Paladin controller", true, game::togglePaladinPad)); // PaladinFold'


class InstallError(Exception):
    pass


def read(path: Path) -> tuple[str, str]:
    raw = path.read_bytes().decode("utf-8")
    eol = "\r\n" if "\r\n" in raw else "\n"
    return raw.replace("\r\n", "\n"), eol


def write(path: Path, text: str, eol: str) -> None:
    path.write_bytes(text.replace("\n", eol).encode("utf-8"))


def once(text: str, needle: str, where: str) -> int:
    n = text.count(needle)
    if n != 1:
        raise InstallError(f"{where}: expected exactly one '{needle.strip()}', found {n}. "
                           "Upstream changed; the patch needs updating.")
    return text.index(needle)


def patch_game(text: str) -> str:
    for req in GAME_REQUIRED:
        if req not in text:
            raise InstallError(f"Game.java: missing '{req}'. Unsupported Artemis version.")
    i = once(text, GAME_BLOCK_ANCHOR, "Game.java")
    text = text[:i] + GAME_BLOCK + text[i:]
    for anchor, insert in GAME_HOOKS:
        j = once(text, anchor, "Game.java") + len(anchor)
        text = text[:j] + insert + text[j:]
    return text


def patch_menu(text: str) -> str:
    i = once(text, MENU_ANCHOR, "GameMenu.java")
    line_start = text.rfind("\n", 0, i) + 1
    indent = text[line_start:i]
    j = i + len(MENU_ANCHOR)
    return text[:j] + "\n" + indent + MENU_LINE + text[j:]


def unpatch(text: str) -> str:
    out, skipping = [], False
    for line in text.split("\n"):
        if ">>> " + MARK in line:
            skipping = True
            continue
        if skipping:
            if "<<< " + MARK in line:
                skipping = False
                out.append(None)  # marks the blank line we added after the block
            continue
        if line.rstrip().endswith("// " + MARK):
            continue
        out.append(line)
    if skipping:
        raise InstallError("Unterminated PaladinFold block; restore the file with git checkout.")
    result = []
    for k, line in enumerate(out):
        if line is None:
            # drop the single blank line that followed the block
            if k + 1 < len(out) and out[k + 1] == "":
                out[k + 1] = None
            continue
        result.append(line)
    return "\n".join(result)


def overlay_files() -> list[tuple[Path, Path]]:
    pairs = []
    for src in sorted((OVERLAY / "app").rglob("*")):
        if src.is_file():
            pairs.append((src, src.relative_to(OVERLAY)))
    pairs.append((LAYOUT_SRC, ASSET_REL))
    for src in sorted(CLASS_DIR.glob("*.layout.json")):
        pairs.append((src, TEMPLATES_REL / src.name))
    return pairs


def install(repo: Path, dry: bool) -> None:
    game_p, menu_p = repo / GAME_REL, repo / MENU_REL
    for p in (game_p, menu_p):
        if not p.is_file():
            raise InstallError(f"{p} not found. Pass the root of an Artemis checkout.")
    game, game_eol = read(game_p)
    menu, menu_eol = read(menu_p)
    if MARK in game or MARK in menu:
        raise InstallError("Already installed. Run with --uninstall first to reinstall.")
    new_game, new_menu = patch_game(game), patch_menu(menu)

    copies = overlay_files()
    for src, rel in copies:
        dst = repo / rel
        if dst.exists() and dst.read_bytes() != src.read_bytes():
            raise InstallError(f"{dst} exists with different content; refusing to overwrite.")

    for src, rel in copies:
        print(("would copy " if dry else "copy ") + str(rel))
    print(("would patch " if dry else "patch ") + str(GAME_REL))
    print(("would patch " if dry else "patch ") + str(MENU_REL))
    if dry:
        return
    for src, rel in copies:
        dst = repo / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
    write(game_p, new_game, game_eol)
    write(menu_p, new_menu, menu_eol)
    print("Installed. Review with: git -C <repo> diff --stat && git -C <repo> status")


def uninstall(repo: Path, dry: bool) -> None:
    for rel in (GAME_REL, MENU_REL):
        p = repo / rel
        text, eol = read(p)
        if MARK not in text:
            print(f"{rel}: no PaladinFold changes")
            continue
        new = unpatch(text)
        print(("would restore " if dry else "restore ") + str(rel))
        if not dry:
            write(p, new, eol)
    for src, rel in overlay_files():
        dst = repo / rel
        if dst.exists():
            print(("would remove " if dry else "remove ") + str(rel))
            if not dry:
                dst.unlink()
    if not dry:
        for d in (repo / "app/src/main/java/com/limelight/paladin", repo / "app/src/main/assets/paladin"):
            # remove now-empty directories, deepest first
            if d.exists():
                for sub in sorted((x for x in d.rglob("*") if x.is_dir()), reverse=True):
                    if not any(sub.iterdir()):
                        sub.rmdir()
                if not any(d.iterdir()):
                    d.rmdir()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("repo", type=Path, help="root of the Artemis (moonlight-android) checkout")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--uninstall", action="store_true")
    a = ap.parse_args()
    try:
        (uninstall if a.uninstall else install)(a.repo.resolve(), a.dry_run)
    except InstallError as e:
        print("ERROR:", e, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
