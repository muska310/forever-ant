package com.limelight.paladin.core;

import android.view.KeyEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Friendly key names used in layout JSON ("1", "F5", "SPACE", "SHIFT") mapped to
 * android.view.KeyEvent key codes. Artemis's KeyboardTranslator then converts the
 * Android key code into the Windows virtual key that Apollo injects.
 *
 * Only keys that upstream KeyboardTranslator handles are listed. tools/check_keys.py
 * verifies this list against an Artemis checkout.
 */
public final class KeyNames {
    private static final Map<String, Integer> NAME_TO_CODE;
    private static final Map<Integer, String> CODE_TO_NAME;

    static {
        Map<String, Integer> m = new HashMap<>();
        for (char c = 'A'; c <= 'Z'; c++) m.put(String.valueOf(c), KeyEvent.KEYCODE_A + (c - 'A'));
        for (char c = '0'; c <= '9'; c++) m.put(String.valueOf(c), KeyEvent.KEYCODE_0 + (c - '0'));
        for (int i = 0; i <= 9; i++) m.put("NUMPAD_" + i, KeyEvent.KEYCODE_NUMPAD_0 + i);
        for (int i = 1; i <= 12; i++) m.put("F" + i, KeyEvent.KEYCODE_F1 + (i - 1));

        m.put("SPACE", KeyEvent.KEYCODE_SPACE);
        m.put("TAB", KeyEvent.KEYCODE_TAB);
        m.put("ENTER", KeyEvent.KEYCODE_ENTER);
        m.put("ESCAPE", KeyEvent.KEYCODE_ESCAPE);
        m.put("BACKSPACE", KeyEvent.KEYCODE_DEL);
        m.put("DELETE", KeyEvent.KEYCODE_FORWARD_DEL);
        m.put("INSERT", KeyEvent.KEYCODE_INSERT);
        m.put("HOME", KeyEvent.KEYCODE_MOVE_HOME);
        m.put("END", KeyEvent.KEYCODE_MOVE_END);
        m.put("PAGE_UP", KeyEvent.KEYCODE_PAGE_UP);
        m.put("PAGE_DOWN", KeyEvent.KEYCODE_PAGE_DOWN);
        m.put("UP", KeyEvent.KEYCODE_DPAD_UP);
        m.put("DOWN", KeyEvent.KEYCODE_DPAD_DOWN);
        m.put("LEFT", KeyEvent.KEYCODE_DPAD_LEFT);
        m.put("RIGHT", KeyEvent.KEYCODE_DPAD_RIGHT);

        m.put("MINUS", KeyEvent.KEYCODE_MINUS);
        m.put("EQUALS", KeyEvent.KEYCODE_EQUALS);
        m.put("GRAVE", KeyEvent.KEYCODE_GRAVE);
        m.put("LEFT_BRACKET", KeyEvent.KEYCODE_LEFT_BRACKET);
        m.put("RIGHT_BRACKET", KeyEvent.KEYCODE_RIGHT_BRACKET);
        m.put("BACKSLASH", KeyEvent.KEYCODE_BACKSLASH);
        m.put("SEMICOLON", KeyEvent.KEYCODE_SEMICOLON);
        m.put("APOSTROPHE", KeyEvent.KEYCODE_APOSTROPHE);
        m.put("COMMA", KeyEvent.KEYCODE_COMMA);
        m.put("PERIOD", KeyEvent.KEYCODE_PERIOD);
        m.put("SLASH", KeyEvent.KEYCODE_SLASH);

        m.put("NUMPAD_ADD", KeyEvent.KEYCODE_NUMPAD_ADD);
        m.put("NUMPAD_SUBTRACT", KeyEvent.KEYCODE_NUMPAD_SUBTRACT);
        m.put("NUMPAD_MULTIPLY", KeyEvent.KEYCODE_NUMPAD_MULTIPLY);
        m.put("NUMPAD_DIVIDE", KeyEvent.KEYCODE_NUMPAD_DIVIDE);
        m.put("NUMPAD_DOT", KeyEvent.KEYCODE_NUMPAD_DOT);
        m.put("NUM_LOCK", KeyEvent.KEYCODE_NUM_LOCK);
        m.put("CAPS_LOCK", KeyEvent.KEYCODE_CAPS_LOCK);
        m.put("SCROLL_LOCK", KeyEvent.KEYCODE_SCROLL_LOCK);

        m.put("SHIFT", KeyEvent.KEYCODE_SHIFT_LEFT);
        m.put("CTRL", KeyEvent.KEYCODE_CTRL_LEFT);
        m.put("ALT", KeyEvent.KEYCODE_ALT_LEFT);
        m.put("SHIFT_RIGHT", KeyEvent.KEYCODE_SHIFT_RIGHT);
        m.put("CTRL_RIGHT", KeyEvent.KEYCODE_CTRL_RIGHT);
        m.put("ALT_RIGHT", KeyEvent.KEYCODE_ALT_RIGHT);

        NAME_TO_CODE = Collections.unmodifiableMap(m);
        Map<Integer, String> r = new HashMap<>();
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            // Prefer the short alias ("SHIFT") when two names share a code.
            String prev = r.get(e.getValue());
            if (prev == null || e.getKey().length() < prev.length()) r.put(e.getValue(), e.getKey());
        }
        CODE_TO_NAME = Collections.unmodifiableMap(r);
    }

    private KeyNames() {}

    /** @return the Android key code, or -1 if the name is unknown. */
    public static int code(String name) {
        if (name == null) return -1;
        Integer c = NAME_TO_CODE.get(name.trim().toUpperCase(Locale.ROOT));
        return c == null ? -1 : c;
    }

    public static String name(int code) {
        String n = CODE_TO_NAME.get(code);
        return n == null ? ("KEYCODE_" + code) : n;
    }

    public static boolean isShift(int c) { return c == KeyEvent.KEYCODE_SHIFT_LEFT || c == KeyEvent.KEYCODE_SHIFT_RIGHT; }
    public static boolean isCtrl(int c)  { return c == KeyEvent.KEYCODE_CTRL_LEFT || c == KeyEvent.KEYCODE_CTRL_RIGHT; }
    public static boolean isAlt(int c)   { return c == KeyEvent.KEYCODE_ALT_LEFT || c == KeyEvent.KEYCODE_ALT_RIGHT; }
    public static boolean isModifier(int c) { return isShift(c) || isCtrl(c) || isAlt(c); }

    public static Map<String, Integer> all() { return NAME_TO_CODE; }
}
