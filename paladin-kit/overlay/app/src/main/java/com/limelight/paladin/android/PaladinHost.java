package com.limelight.paladin.android;

import android.app.Activity;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.limelight.paladin.core.ControllerEngine;
import com.limelight.paladin.core.InputSink;
import com.limelight.paladin.core.Layout;

/**
 * Owns the controller view inside the Game activity. Game.java only calls toggle(), hide(),
 * releaseAll() and onConfigurationChanged(); everything else lives here so the upstream
 * patch stays small.
 *
 * Sizing: in "auto" mode the controller fills the space below the video (Artemis must use
 * Top Center display + Fit). If that space is implausible (under 20% or over 80% of the
 * screen) it falls back to the layout's fraction. In landscape it uses the space below the
 * video the same way; if there is none (the video fills the screen) it is drawn see-through
 * over the bottom of the game instead.
 */
public final class PaladinHost {
    private static final String TAG = LayoutStore.TAG;

    private final Activity activity;
    private final InputSink sink;
    private PaladinControllerView view;
    private FrameLayout root;
    private View stream;
    private Layout layout;
    private PaladinEditor editor;
    private ChatBar chat;
    private boolean overlayToastShown;
    private final View.OnLayoutChangeListener rootListener =
            (v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l != or - ol || b - t != ob - ot) postRelayout();
            };
    private final View.OnLayoutChangeListener streamListener =
            (v, l, t, r, b, ol, ot, or, ob) -> {
                if (b != ob || t != ot) postRelayout();
            };

    public PaladinHost(Activity activity, InputSink sink) {
        this.activity = activity;
        this.sink = sink;
    }

    public boolean isShowing() { return view != null; }

    public void toggle(FrameLayout root, View streamContainer) {
        if (view != null) hide(); else show(root, streamContainer);
    }

    public void show(FrameLayout root, View streamContainer) {
        if (view != null) return;
        LayoutStore.Result res;
        try {
            res = LayoutStore.load(activity);
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot load any layout", e);
            Toast.makeText(activity, "Paladin controller: no usable layout", Toast.LENGTH_LONG).show();
            return;
        }
        if (res.warning != null) Toast.makeText(activity, res.warning, Toast.LENGTH_LONG).show();
        this.root = root;
        this.stream = streamContainer;
        this.layout = res.layout;
        final ChatBar bar = new ChatBar(activity, root, sink);
        chat = bar;
        // Same sink, plus client-side actions (the chat box button) handled here.
        InputSink withActions = new InputSink() {
            @Override public void key(int code, boolean down) { sink.key(code, down); }
            @Override public void mouseButton(int b, boolean down) { sink.mouseButton(b, down); }
            @Override public void mouseMove(int dx, int dy) { sink.mouseMove(dx, dy); }
            @Override public void text(String s) { sink.text(s); }
            @Override public void scroll(int notches) { sink.scroll(notches); }
            @Override public void action(String name) {
                if ("keyboard".equals(name)) root.post(() -> { if (chat == bar) { releaseAll(); bar.show(); } });
            }
        };
        view = new PaladinControllerView(activity, new ControllerEngine(res.layout, withActions), res.layout.settings.haptics);
        view.setListener(this::startEditor);
        root.addView(view, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                Math.max(1, root.getHeight() / 2), Gravity.BOTTOM));
        view.bringToFront();
        root.addOnLayoutChangeListener(rootListener);
        if (stream != null) stream.addOnLayoutChangeListener(streamListener);
        postRelayout();
        Log.i(TAG, "Controller shown: " + res.layout.name + " (" + res.source + ")");
    }

    public void hide() {
        if (view == null) return;
        if (editor != null) { editor.dismiss(); editor = null; } // unsaved edits are discarded
        if (chat != null) { chat.dismiss(); chat = null; }
        view.releaseAll();
        root.removeOnLayoutChangeListener(rootListener);
        if (stream != null) stream.removeOnLayoutChangeListener(streamListener);
        root.removeView(view);
        view = null;
        stream = null;
        layout = null;
    }

    public boolean isEditing() { return editor != null; }

    /** Opens the in-app editor on the layout in use (also reachable by holding the pencil). */
    public void startEditor() {
        if (view == null || editor != null) return;
        Object tree;
        try {
            tree = LayoutStore.loadTree(activity);
        } catch (Exception e) {
            Log.e(TAG, "Editor: cannot load layout", e);
            Toast.makeText(activity, "Cannot open the editor: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        view.releaseAll();
        final PaladinControllerView editing = view;
        PaladinEditor ed = new PaladinEditor(activity, root, editing, tree, saved -> {
            editor = null;
            // Reload from disk with the real input sink (a cancelled edit reloads the old file).
            FrameLayout r = root;
            View s = stream;
            hide();
            show(r, s);
        });
        if (!ed.start()) {
            Toast.makeText(activity, "This layout cannot be edited", Toast.LENGTH_LONG).show();
            return;
        }
        editor = ed;
        postRelayout();
        Log.i(TAG, "Editor opened");
    }

    public void releaseAll() {
        if (view != null) view.releaseAll();
    }

    public void onConfigurationChanged() {
        if (view == null) return;
        view.releaseAll();
        postRelayout();
    }

    private void postRelayout() {
        if (root != null) root.post(this::relayout);
    }

    private void relayout() {
        if (view == null) return;
        int rw = root.getWidth(), rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return;
        boolean landscape = rw >= rh;
        if (view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
        int height = (int) Math.round(rh * layout.settings.areaFraction);
        boolean overGame = false;
        if (Layout.Settings.AREA_AUTO.equals(layout.settings.areaMode) && stream != null && stream.getHeight() > 0) {
            int below = rh - stream.getBottom();
            if (below >= rh * 0.2 && below <= rh * 0.8) {
                height = below;
            } else if (landscape) {
                // The video fills the screen: draw the controller over the bottom of the game.
                height = (int) Math.round(rh * 0.45);
                overGame = true;
            }
        } else if (landscape) {
            overGame = true;
        }
        view.setAlpha(overGame ? 0.7f : 1f);
        if (overGame && !overlayToastShown) {
            overlayToastShown = true;
            Toast.makeText(activity, "No room below the game, so the controller is see-through. "
                    + "Turn on Display in Top Center to give it its own space.", Toast.LENGTH_LONG).show();
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        if (lp.height != height) {
            view.releaseAll();
            lp.height = height;
            view.setLayoutParams(lp);
        }
        if (editor != null) editor.onControllerLayout(height, true);
    }
}
