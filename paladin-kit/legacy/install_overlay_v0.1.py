"""Install original prototype source into a local Artemis checkout. No networking."""
from pathlib import Path
import argparse, re, shutil
p=argparse.ArgumentParser();p.add_argument('repo',type=Path);a=p.parse_args()
folder=a.repo/'app/src/main/java/com/limelight'; game=folder/'Game.java'; overlay=folder/'PaladinPad.java'
s=game.read_text(encoding='utf-8')
if 'private PaladinPad paladinPad;' in s or overlay.exists(): raise SystemExit('Overlay appears installed; use a fresh checkout.')
# Fail closed if upstream changes, rather than silently patching the wrong place.
start='public void toggleKeyboardController(){'
pause='protected void onPause() {'
stop='protected void onStop() {'
for needle in [start,pause,stop]:
    if s.count(needle)!=1: raise SystemExit('Unexpected upstream source; missing or repeated '+needle)
for needle in ['keyboardEvent(boolean buttonDown, short keyCode)', 'mouseButtonEvent(int buttonId, boolean down)', 'mouseMove(int deltaX, int deltaY)', 'prefConfig.alignDisplayTopCenter', 'rootView = streamContainer.getParent()', 'EvdevListener.BUTTON_RIGHT']:
    if needle not in s: raise SystemExit('Unsupported source version: '+needle)
# Add fields and helper immediately before the existing public toggle method.
helper='''private PaladinPad paladinPad;
    private void hidePaladinPad() {
        if (paladinPad != null) {
            paladinPad.releaseAll();
            ((FrameLayout) rootView).removeView(paladinPad);
            paladinPad = null;
        }
    }
    private void togglePaladinPad() {
        if (paladinPad != null) { hidePaladinPad(); return; }
        if (!connected || !(rootView instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) rootView;
        if (root.getHeight() <= 0 || root.getHeight() <= root.getWidth()) {
            Toast.makeText(this, "Paladin Pad: use portrait mode on the unfolded phone", Toast.LENGTH_LONG).show();
            return;
        }
        if (virtualController != null) virtualController.hide();
        if (keyBoardController != null) keyBoardController.hide();
        if (keyBoardLayoutController != null) keyBoardLayoutController.hide();
        paladinPad = new PaladinPad(this, new PaladinPad.Input() {
            public void key(int code, boolean down) { if (connected) keyboardEvent(down, (short) code); }
            public void look(boolean down) { if (connected) mouseButtonEvent(EvdevListener.BUTTON_RIGHT, down); }
            public void move(int dx, int dy) { if (connected) mouseMove(dx, dy); }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, root.getHeight()/2, Gravity.BOTTOM);
        root.addView(paladinPad, lp);
        paladinPad.bringToFront();
    }
    '''
s=s.replace(start,helper+start+'\n        if (prefConfig.alignDisplayTopCenter) { togglePaladinPad(); return; }',1)
s=s.replace(pause,pause+'\n        hidePaladinPad();',1).replace(stop,stop+'\n        hidePaladinPad();',1)
config='public void onConfigurationChanged(Configuration newConfig) {'
if s.count(config)!=1: raise SystemExit('Unexpected configuration hook')
s=s.replace(config,config+'\n        hidePaladinPad();',1)
backup=game.with_suffix('.java.paladin-backup')
if backup.exists(): raise SystemExit('Backup exists; refusing overwrite')
shutil.copy2(game,backup); shutil.copy2(Path(__file__).with_name('PaladinPad.java'),overlay); game.write_text(s,encoding='utf-8')
print('Prototype installed. Review git diff and build using the upstream instructions. Backup:',backup)
