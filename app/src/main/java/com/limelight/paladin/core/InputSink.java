package com.limelight.paladin.core;

/**
 * Where the controller sends input. Game.java implements this by forwarding to
 * Artemis's existing keyboardEvent / mouseButtonEvent / mouseMove methods, so the
 * paladin package never touches the streaming connection directly.
 */
public interface InputSink {
    int MOUSE_LEFT = 1;
    int MOUSE_RIGHT = 2;
    int MOUSE_MIDDLE = 3;

    /** @param androidKeyCode an android.view.KeyEvent.KEYCODE_* value */
    void key(int androidKeyCode, boolean down);

    /** @param button one of MOUSE_LEFT, MOUSE_RIGHT, MOUSE_MIDDLE */
    void mouseButton(int button, boolean down);

    /** Relative mouse movement in host pixels. */
    void mouseMove(int dx, int dy);

    /** Mouse wheel: positive scrolls up (in WoW: zoom the camera in), in notches. Optional. */
    default void scroll(int notches) {}

    /** Types text on the host as Unicode characters (not key presses). Optional. */
    default void text(String s) {}

    /** A button with a client-side action (e.g. "keyboard" opens the chat box) was pressed. Optional. */
    default void action(String name) {}
}
