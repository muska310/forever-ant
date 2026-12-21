package com.limelight.paladin.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Colours used to draw the controller. All values are ARGB ints. */
public final class Theme {
    public final String preset;
    public final int background;
    public final int abilityFill, abilityBorder;
    public final int utilityFill, utilityBorder;
    public final int tabFill, tabActiveFill;
    public final int padFill, padBorder;
    public final int knob;
    public final int pressedFill;
    public final int text, accent;

    Theme(String preset, Map<String, Integer> c) {
        this.preset = preset;
        background = c.get("background");
        abilityFill = c.get("abilityFill");
        abilityBorder = c.get("abilityBorder");
        utilityFill = c.get("utilityFill");
        utilityBorder = c.get("utilityBorder");
        tabFill = c.get("tabFill");
        tabActiveFill = c.get("tabActiveFill");
        padFill = c.get("padFill");
        padBorder = c.get("padBorder");
        knob = c.get("knob");
        pressedFill = c.get("pressedFill");
        text = c.get("text");
        accent = c.get("accent");
    }

    /** Colour keys a theme object may override in JSON. */
    public static final String[] KEYS = {
            "background", "abilityFill", "abilityBorder", "utilityFill", "utilityBorder",
            "tabFill", "tabActiveFill", "padFill", "padBorder", "knob", "pressedFill", "text", "accent"
    };

    private static final Map<String, Map<String, Integer>> PRESETS;

    static {
        Map<String, Map<String, Integer>> p = new LinkedHashMap<>();
        p.put("classic-red-gold", colors(
                0xFF241E1B, 0xFF453B56, 0xFFE4BF75, 0xFF74281F, 0xFFE4BF75,
                0xFF2E2622, 0xFF3C332B, 0xFF3C332B, 0xFFE4BF75, 0xFF3986C4,
                0xFFB17828, 0xFFF4E6BC, 0xFFE4BF75));
        p.put("amoled-black", colors(
                0xFF000000, 0xFF111111, 0xFF5A5A5A, 0xFF111111, 0xFF5A5A5A,
                0xFF000000, 0xFF222222, 0xFF0A0A0A, 0xFF5A5A5A, 0xFFB0B0B0,
                0xFF3A3A3A, 0xFFE6E6E6, 0xFFE6E6E6));
        PRESETS = Collections.unmodifiableMap(p);
    }

    private static Map<String, Integer> colors(int... v) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < KEYS.length; i++) m.put(KEYS[i], v[i]);
        return m;
    }

    public static boolean hasPreset(String name) { return PRESETS.containsKey(name); }

    public static Iterable<String> presetNames() { return PRESETS.keySet(); }

    /** Preset colours with optional overrides applied. Unknown preset falls back to classic. */
    static Theme build(String preset, Map<String, Integer> overrides) {
        Map<String, Integer> base = PRESETS.get(preset);
        if (base == null) { preset = "classic-red-gold"; base = PRESETS.get(preset); }
        Map<String, Integer> c = new LinkedHashMap<>(base);
        if (overrides != null) c.putAll(overrides);
        return new Theme(preset, c);
    }

    public static Theme defaultTheme() { return build("classic-red-gold", null); }
}
