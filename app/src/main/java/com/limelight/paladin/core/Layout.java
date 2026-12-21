package com.limelight.paladin.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory controller layout (schema v1). Built by LayoutParser; read-only afterwards.
 *
 * Coordinates: every element has x, y, w, h as fractions (0..1) of a design canvas whose
 * width/height ratio is {@link #aspect}. The view fits that canvas into the controller
 * pane with uniform scaling, so circles stay round on any screen.
 */
public final class Layout {
    public static final int SCHEMA_VERSION = 1;

    public final int schemaVersion;
    public final String id;
    public final String name;
    public final String game;
    public final double aspect;
    public final Theme theme;
    public final Settings settings;
    /** Elements drawn on every page (movement, camera, utility keys, page tabs). */
    public final List<Element> shared;
    public final List<Page> pages;
    private final Map<String, Page> pageById;

    Layout(int schemaVersion, String id, String name, String game, double aspect, Theme theme,
           Settings settings, List<Element> shared, List<Page> pages) {
        this.schemaVersion = schemaVersion;
        this.id = id;
        this.name = name;
        this.game = game;
        this.aspect = aspect;
        this.theme = theme;
        this.settings = settings;
        this.shared = Collections.unmodifiableList(new ArrayList<>(shared));
        this.pages = Collections.unmodifiableList(new ArrayList<>(pages));
        Map<String, Page> m = new LinkedHashMap<>();
        for (Page p : pages) m.put(p.id, p);
        this.pageById = Collections.unmodifiableMap(m);
    }

    public Page page(String pageId) { return pageById.get(pageId); }

    /** Elements visible on the given page: page elements first, then shared ones. */
    public List<Element> visible(String pageId) {
        List<Element> out = new ArrayList<>();
        Page p = page(pageId);
        if (p != null) out.addAll(p.elements);
        out.addAll(shared);
        return out;
    }

    public static final class Settings {
        public static final String AREA_AUTO = "auto";
        public static final String AREA_FRACTION = "fraction";

        public final boolean haptics;
        /** "auto" = everything below the video; "fraction" = fixed share of the screen. */
        public final String areaMode;
        /** Controller share of screen height for "fraction", and fallback for "auto". */
        public final double areaFraction;

        Settings(boolean haptics, String areaMode, double areaFraction) {
            this.haptics = haptics;
            this.areaMode = areaMode;
            this.areaFraction = areaFraction;
        }
    }

    public static final class Page {
        public final String id;
        public final String label;
        public final List<Element> elements;

        Page(String id, String label, List<Element> elements) {
            this.id = id;
            this.label = label;
            this.elements = Collections.unmodifiableList(new ArrayList<>(elements));
        }
    }

    public enum Type { BUTTON, PAGE_SWITCH, JOYSTICK, TRACKPAD }

    public enum Behavior { MOMENTARY, TOGGLE }

    public static final class Element {
        public final String id;
        public final Type type;
        public final String label;
        /** Optional placeholder glyph drawn above the label (e.g. a Unicode symbol). */
        public final String symbol;
        /** Optional icon file name in the user's paladin/icons folder (bare name, validated). */
        public final String icon;
        public final double x, y, w, h;
        /** Theme style class: "ability", "utility", "tab" or "pad". */
        public final String style;
        /** "rounded", "rect" or "circle". */
        public final String shape;
        /** Per-element colour overrides (ARGB) or null to use the theme. */
        public final Integer fill, border, textColor;
        public final double opacity;

        // BUTTON
        /** Keys pressed in order and released in reverse (modifiers first). */
        public final int[] keys;
        /** InputSink.MOUSE_* or 0. */
        public final int mouseButton;
        public final Behavior behavior;
        /** Client-side action instead of keys ("keyboard" = open the chat box), or null. */
        public final String action;

        // PAGE_SWITCH
        public final String targetPage;

        // JOYSTICK
        public final int keyUp, keyDown, keyLeft, keyRight;
        /** Fraction of the radius that sends nothing. */
        public final double deadzone;
        /** 4 or 8. */
        public final int directions;

        // TRACKPAD
        /** Mouse button held while dragging (InputSink.MOUSE_*), or 0 for plain cursor movement. */
        public final int dragButton;
        /** Mouse button clicked on a quick tap, or 0 for none. */
        public final int tapButton;
        public final double sensitivity;
        public final boolean invertY;
        /** Two fingers on the pad send the mouse wheel: spread = wheel up, pinch = wheel down. */
        public final boolean pinchZoom;
        /** Swap the pinch direction. */
        public final boolean reversePinch;

        Element(Builder b) {
            id = b.id; type = b.type; label = b.label; symbol = b.symbol; icon = b.icon;
            x = b.x; y = b.y; w = b.w; h = b.h;
            style = b.style; shape = b.shape; fill = b.fill; border = b.border; textColor = b.textColor;
            opacity = b.opacity;
            keys = b.keys == null ? new int[0] : b.keys.clone();
            mouseButton = b.mouseButton; behavior = b.behavior; action = b.action;
            targetPage = b.targetPage;
            keyUp = b.keyUp; keyDown = b.keyDown; keyLeft = b.keyLeft; keyRight = b.keyRight;
            deadzone = b.deadzone; directions = b.directions;
            dragButton = b.dragButton; tapButton = b.tapButton; sensitivity = b.sensitivity; invertY = b.invertY;
            pinchZoom = b.pinchZoom; reversePinch = b.reversePinch;
        }

        public boolean hasBinding() { return keys.length > 0 || mouseButton != 0 || action != null; }

        static final class Builder {
            String id; Type type; String label = ""; String symbol; String icon;
            double x, y, w, h;
            String style = "utility"; String shape = "rounded";
            Integer fill, border, textColor; double opacity = 1.0;
            int[] keys; int mouseButton; Behavior behavior = Behavior.MOMENTARY; String action;
            String targetPage;
            int keyUp = -1, keyDown = -1, keyLeft = -1, keyRight = -1;
            double deadzone = 0.15; int directions = 8;
            int dragButton = InputSink.MOUSE_RIGHT; int tapButton = 0; double sensitivity = 1.0; boolean invertY;
            boolean pinchZoom = true, reversePinch;

            Element build() { return new Element(this); }
        }
    }
}
