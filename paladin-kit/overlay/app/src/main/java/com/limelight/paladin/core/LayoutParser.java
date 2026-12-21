package com.limelight.paladin.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Converts a parsed JSON tree (Map / List / String / Number / Boolean / null) into a
 * {@link Layout}, validating everything. All problems are collected and reported together
 * so a user editing a file by hand sees every mistake at once.
 *
 * The tree form keeps this class free of Android dependencies so it can be unit tested on
 * a desktop JVM; on Android, JsonTree converts org.json objects into it.
 */
public final class LayoutParser {
    public static final int MAX_PAGES = 16;
    public static final int MAX_ELEMENTS = 256;
    public static final int MAX_LABEL = 48;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.\\-]{1,64}");
    private static final Pattern ICON = Pattern.compile("[A-Za-z0-9_\\-][A-Za-z0-9_.\\-]{0,63}\\.(?i:png|jpe?g|webp)");
    private static final double EPS = 1e-6;

    private final List<String> problems = new ArrayList<>();
    private final Set<String> ids = new HashSet<>();
    private int elementCount;

    private LayoutParser() {}

    public static Layout parse(Object root) throws LayoutException {
        return new LayoutParser().run(root);
    }

    private Layout run(Object root) throws LayoutException {
        Map<String, Object> o = asMap(root, "$");
        if (o == null) throw new LayoutException(problems);

        Object ver = o.get("schemaVersion");
        if (!(ver instanceof Number) || ((Number) ver).doubleValue() != Layout.SCHEMA_VERSION) {
            // Stop early: other checks are meaningless for an unknown schema.
            throw new LayoutException("schemaVersion must be " + Layout.SCHEMA_VERSION + " (found " + ver + ")");
        }

        String id = str(o, "id", "$", "layout", true);
        String name = str(o, "name", "$", "Untitled layout", false);
        String game = str(o, "game", "$", "", false);
        double aspect = num(o, "aspect", "$", 1.6, 0.5, 4.0);
        Theme theme = theme(o.get("theme"));
        Layout.Settings settings = settings(o.get("settings"));

        List<Layout.Page> pages = new ArrayList<>();
        List<Object> pageList = asList(o.get("pages"), "$.pages");
        if (pageList != null) {
            if (pageList.isEmpty()) problems.add("$.pages must contain at least one page");
            if (pageList.size() > MAX_PAGES) problems.add("$.pages has more than " + MAX_PAGES + " pages");
            Set<String> pageIds = new HashSet<>();
            for (int i = 0; i < pageList.size() && i < MAX_PAGES; i++) {
                String path = "$.pages[" + i + "]";
                Map<String, Object> p = asMap(pageList.get(i), path);
                if (p == null) continue;
                String pid = str(p, "id", path, null, true);
                if (pid != null && !pageIds.add(pid)) problems.add(path + ".id duplicates page '" + pid + "'");
                String label = str(p, "label", path, pid == null ? "" : pid, false);
                List<Layout.Element> els = elements(p.get("elements"), path + ".elements", true);
                pages.add(new Layout.Page(pid == null ? ("page" + i) : pid, label, els));
            }
        }

        List<Layout.Element> shared = o.containsKey("sharedElements")
                ? elements(o.get("sharedElements"), "$.sharedElements", false)
                : new ArrayList<>();

        // Cross-reference checks need every page id.
        Set<String> pageIds = new HashSet<>();
        for (Layout.Page p : pages) pageIds.add(p.id);
        List<Layout.Element> all = new ArrayList<>(shared);
        for (Layout.Page p : pages) all.addAll(p.elements);
        for (Layout.Element e : all) {
            if (e.type == Layout.Type.PAGE_SWITCH && !pageIds.contains(e.targetPage)) {
                problems.add("element '" + e.id + "' switches to unknown page '" + e.targetPage + "'");
            }
        }
        if (elementCount > MAX_ELEMENTS) problems.add("layout has more than " + MAX_ELEMENTS + " elements");

        if (!problems.isEmpty()) throw new LayoutException(problems);
        return new Layout(Layout.SCHEMA_VERSION, id, name, game, aspect, theme, settings, shared, pages);
    }

    // ---- sections -------------------------------------------------------------------------

    private Theme theme(Object t) {
        if (t == null) return Theme.defaultTheme();
        if (t instanceof String) {
            if (!Theme.hasPreset((String) t)) problems.add("$.theme: unknown preset '" + t + "'");
            return Theme.build((String) t, null);
        }
        Map<String, Object> m = asMap(t, "$.theme");
        if (m == null) return Theme.defaultTheme();
        String preset = str(m, "preset", "$.theme", "classic-red-gold", false);
        if (!Theme.hasPreset(preset)) problems.add("$.theme.preset: unknown preset '" + preset + "'");
        Map<String, Integer> overrides = new LinkedHashMap<>();
        Object colors = m.get("colors");
        if (colors != null) {
            Map<String, Object> cm = asMap(colors, "$.theme.colors");
            if (cm != null) {
                Set<String> known = new HashSet<>();
                for (String k : Theme.KEYS) known.add(k);
                for (Map.Entry<String, Object> e : cm.entrySet()) {
                    String path = "$.theme.colors." + e.getKey();
                    if (!known.contains(e.getKey())) { problems.add(path + ": unknown colour key"); continue; }
                    Integer c = color(e.getValue(), path);
                    if (c != null) overrides.put(e.getKey(), c);
                }
            }
        }
        return Theme.build(preset, overrides);
    }

    private Layout.Settings settings(Object s) {
        if (s == null) return new Layout.Settings(true, Layout.Settings.AREA_AUTO, 0.5);
        Map<String, Object> m = asMap(s, "$.settings");
        if (m == null) return new Layout.Settings(true, Layout.Settings.AREA_AUTO, 0.5);
        boolean haptics = bool(m, "haptics", "$.settings", true);
        String mode = Layout.Settings.AREA_AUTO;
        double fraction = 0.5;
        Object area = m.get("controllerArea");
        if (area != null) {
            Map<String, Object> a = asMap(area, "$.settings.controllerArea");
            if (a != null) {
                mode = str(a, "mode", "$.settings.controllerArea", Layout.Settings.AREA_AUTO, false);
                if (!Layout.Settings.AREA_AUTO.equals(mode) && !Layout.Settings.AREA_FRACTION.equals(mode)) {
                    problems.add("$.settings.controllerArea.mode must be 'auto' or 'fraction'");
                    mode = Layout.Settings.AREA_AUTO;
                }
                fraction = num(a, "fraction", "$.settings.controllerArea", 0.5, 0.2, 0.8);
            }
        }
        return new Layout.Settings(haptics, mode, fraction);
    }

    private List<Layout.Element> elements(Object v, String path, boolean required) {
        List<Layout.Element> out = new ArrayList<>();
        if (v == null && !required) return out;
        List<Object> list = asList(v, path);
        if (list == null) return out;
        for (int i = 0; i < list.size(); i++) {
            elementCount++;
            if (elementCount > MAX_ELEMENTS) break;
            Layout.Element e = element(list.get(i), path + "[" + i + "]");
            if (e != null) out.add(e);
        }
        return out;
    }

    private Layout.Element element(Object v, String path) {
        Map<String, Object> o = asMap(v, path);
        if (o == null) return null;
        Layout.Element.Builder b = new Layout.Element.Builder();
        b.id = str(o, "id", path, null, true);
        if (b.id != null) {
            path = path + "{" + b.id + "}";
            if (!ids.add(b.id)) problems.add(path + ": duplicate element id");
        }
        String type = str(o, "type", path, null, true);
        if (type == null) return null;
        switch (type.toLowerCase(Locale.ROOT)) {
            case "button": b.type = Layout.Type.BUTTON; b.style = "utility"; break;
            case "page_switch": b.type = Layout.Type.PAGE_SWITCH; b.style = "tab"; break;
            case "joystick": b.type = Layout.Type.JOYSTICK; b.style = "pad"; b.shape = "circle"; break;
            case "trackpad": b.type = Layout.Type.TRACKPAD; b.style = "pad"; break;
            default:
                problems.add(path + ".type: unknown type '" + type + "'");
                return null;
        }

        b.label = str(o, "label", path, "", false);
        if (b.label.length() > MAX_LABEL) problems.add(path + ".label is longer than " + MAX_LABEL + " characters");
        b.symbol = optStr(o, "symbol", path);
        b.icon = optStr(o, "icon", path);
        if (b.icon != null && !ICON.matcher(b.icon).matches()) {
            // A bare file name only: no folders, so a layout can never point outside the icon folder.
            problems.add(path + ".icon must be a file name like \"judgement.png\" (png, jpg, jpeg or webp, no folders)");
            b.icon = null;
        }
        b.x = num(o, "x", path, Double.NaN, 0, 1);
        b.y = num(o, "y", path, Double.NaN, 0, 1);
        b.w = num(o, "w", path, Double.NaN, 0, 1);
        b.h = num(o, "h", path, Double.NaN, 0, 1);
        if (b.w <= 0 || b.h <= 0) problems.add(path + ": w and h must be greater than 0");
        if (b.x + b.w > 1 + EPS || b.y + b.h > 1 + EPS) problems.add(path + ": element extends past the canvas edge");

        if (o.containsKey("style")) {
            b.style = str(o, "style", path, b.style, false);
            if (!b.style.equals("ability") && !b.style.equals("utility") && !b.style.equals("tab") && !b.style.equals("pad")) {
                problems.add(path + ".style must be ability, utility, tab or pad");
            }
        }
        if (o.containsKey("shape")) {
            b.shape = str(o, "shape", path, b.shape, false);
            if (!b.shape.equals("rounded") && !b.shape.equals("rect") && !b.shape.equals("circle")) {
                problems.add(path + ".shape must be rounded, rect or circle");
            }
        }
        if (o.containsKey("fill")) b.fill = color(o.get("fill"), path + ".fill");
        if (o.containsKey("border")) b.border = color(o.get("border"), path + ".border");
        if (o.containsKey("textColor")) b.textColor = color(o.get("textColor"), path + ".textColor");
        b.opacity = num(o, "opacity", path, 1.0, 0.1, 1.0);

        switch (b.type) {
            case BUTTON: button(o, path, b); break;
            case PAGE_SWITCH: b.targetPage = str(o, "target", path, null, true); break;
            case JOYSTICK: joystick(o, path, b); break;
            case TRACKPAD: trackpad(o, path, b); break;
        }
        return b.build();
    }

    private void button(Map<String, Object> o, String path, Layout.Element.Builder b) {
        String behavior = str(o, "behavior", path, "momentary", false).toLowerCase(Locale.ROOT);
        if (behavior.equals("momentary")) b.behavior = Layout.Behavior.MOMENTARY;
        else if (behavior.equals("toggle")) b.behavior = Layout.Behavior.TOGGLE;
        else problems.add(path + ".behavior must be momentary or toggle");

        Object bind = o.get("binding");
        if (bind == null) return; // unbound button: drawn, sends nothing
        Map<String, Object> m = asMap(bind, path + ".binding");
        if (m == null) return;
        List<Integer> mods = new ArrayList<>(), rest = new ArrayList<>();
        Object keys = m.get("keys");
        if (keys != null) {
            List<Object> kl = asList(keys, path + ".binding.keys");
            if (kl != null) {
                if (kl.size() > 4) problems.add(path + ".binding.keys: at most 4 keys per button");
                Set<Integer> seen = new HashSet<>();
                for (Object k : kl) {
                    int code = keyCode(k, path + ".binding.keys");
                    if (code < 0) continue;
                    if (!seen.add(code)) { problems.add(path + ".binding.keys: '" + k + "' listed twice"); continue; }
                    if (KeyNames.isModifier(code)) mods.add(code); else rest.add(code);
                }
            }
        }
        List<Integer> ordered = new ArrayList<>(mods);
        ordered.addAll(rest);
        b.keys = new int[ordered.size()];
        for (int i = 0; i < ordered.size(); i++) b.keys[i] = ordered.get(i);

        // Artemis treats Ctrl+Alt+Shift+<key> as client shortcuts (Q quits the stream).
        boolean ctrl = false, alt = false, shift = false;
        for (int c : b.keys) { ctrl |= KeyNames.isCtrl(c); alt |= KeyNames.isAlt(c); shift |= KeyNames.isShift(c); }
        if (ctrl && alt && shift) {
            problems.add(path + ".binding: Ctrl+Alt+Shift together is reserved by Artemis for client shortcuts");
        }

        if (m.containsKey("mouse")) b.mouseButton = mouse(m.get("mouse"), path + ".binding.mouse", false);
        if (m.containsKey("action")) {
            Object a = m.get("action");
            if (!"keyboard".equals(a)) problems.add(path + ".binding.action must be \"keyboard\"");
            else if (b.keys.length > 0 || b.mouseButton != 0) problems.add(path + ".binding: an action button cannot also send keys or mouse buttons");
            else b.action = "keyboard";
            return;
        }
        if (b.keys.length == 0 && b.mouseButton == 0 && (keys != null || m.containsKey("mouse"))) {
            problems.add(path + ".binding has no usable keys or mouse button");
        }
    }

    private void joystick(Map<String, Object> o, String path, Layout.Element.Builder b) {
        Map<String, Object> k = asMap(o.get("keys"), path + ".keys");
        if (k != null) {
            b.keyUp = keyCode(k.get("up"), path + ".keys.up");
            b.keyDown = keyCode(k.get("down"), path + ".keys.down");
            b.keyLeft = keyCode(k.get("left"), path + ".keys.left");
            b.keyRight = keyCode(k.get("right"), path + ".keys.right");
            Set<Integer> s = new HashSet<>();
            s.add(b.keyUp); s.add(b.keyDown); s.add(b.keyLeft); s.add(b.keyRight);
            if (s.size() < 4 && !s.contains(-1)) problems.add(path + ".keys: the four directions need different keys");
        }
        b.deadzone = num(o, "deadzone", path, 0.15, 0.0, 0.9);
        double d = num(o, "directions", path, 8, 4, 8);
        if (d != 4 && d != 8) problems.add(path + ".directions must be 4 or 8");
        b.directions = (int) d;
    }

    private void trackpad(Map<String, Object> o, String path, Layout.Element.Builder b) {
        b.dragButton = o.containsKey("dragButton") ? mouse(o.get("dragButton"), path + ".dragButton", true) : InputSink.MOUSE_RIGHT;
        b.tapButton = o.containsKey("tapButton") ? mouse(o.get("tapButton"), path + ".tapButton", true) : 0;
        b.sensitivity = num(o, "sensitivity", path, 1.0, 0.1, 10.0);
        b.invertY = bool(o, "invertY", path, false);
        b.pinchZoom = bool(o, "pinchZoom", path, true);
        b.reversePinch = bool(o, "reversePinch", path, false);
    }

    // ---- primitives -----------------------------------------------------------------------

    private int keyCode(Object v, String path) {
        if (!(v instanceof String)) { problems.add(path + ": expected a key name string"); return -1; }
        int c = KeyNames.code((String) v);
        if (c < 0) problems.add(path + ": unknown key '" + v + "'");
        return c;
    }

    private int mouse(Object v, String path, boolean allowNone) {
        if (!(v instanceof String)) { problems.add(path + ": expected LEFT, RIGHT or MIDDLE"); return 0; }
        String s = ((String) v).toUpperCase(Locale.ROOT);
        if (s.equals("LEFT")) return InputSink.MOUSE_LEFT;
        if (s.equals("RIGHT")) return InputSink.MOUSE_RIGHT;
        if (s.equals("MIDDLE")) return InputSink.MOUSE_MIDDLE;
        if (s.equals("NONE") && allowNone) return 0;
        problems.add(path + ": expected LEFT, RIGHT, MIDDLE" + (allowNone ? " or NONE" : ""));
        return 0;
    }

    private Integer color(Object v, String path) {
        if (v instanceof String) {
            String s = (String) v;
            if (s.matches("#[0-9A-Fa-f]{6}")) return 0xFF000000 | (int) Long.parseLong(s.substring(1), 16);
            if (s.matches("#[0-9A-Fa-f]{8}")) return (int) Long.parseLong(s.substring(1), 16);
        }
        problems.add(path + ": colours must be \"#RRGGBB\" or \"#AARRGGBB\"");
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object v, String path) {
        if (v instanceof Map) return (Map<String, Object>) v;
        problems.add(path + ": expected an object");
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Object> asList(Object v, String path) {
        if (v instanceof List) return (List<Object>) v;
        problems.add(path + ": expected an array");
        return null;
    }

    private String str(Map<String, Object> o, String key, String path, String def, boolean required) {
        Object v = o.get(key);
        if (v == null) {
            if (required) problems.add(path + "." + key + " is required");
            return def;
        }
        if (!(v instanceof String)) { problems.add(path + "." + key + " must be a string"); return def; }
        String s = (String) v;
        if (key.equals("id") || key.equals("target")) {
            if (!ID.matcher(s).matches()) problems.add(path + "." + key + ": use 1-64 letters, digits, '.', '_' or '-'");
        }
        return s;
    }

    private String optStr(Map<String, Object> o, String key, String path) {
        Object v = o.get(key);
        if (v == null) return null;
        if (!(v instanceof String)) { problems.add(path + "." + key + " must be a string"); return null; }
        return (String) v;
    }

    private double num(Map<String, Object> o, String key, String path, double def, double min, double max) {
        Object v = o.get(key);
        if (v == null) {
            if (Double.isNaN(def)) problems.add(path + "." + key + " is required");
            return Double.isNaN(def) ? 0 : def;
        }
        if (!(v instanceof Number)) { problems.add(path + "." + key + " must be a number"); return Double.isNaN(def) ? 0 : def; }
        double d = ((Number) v).doubleValue();
        if (Double.isNaN(d) || d < min - EPS || d > max + EPS) {
            problems.add(path + "." + key + " must be between " + min + " and " + max + " (found " + d + ")");
        }
        return d;
    }

    private boolean bool(Map<String, Object> o, String key, String path, boolean def) {
        Object v = o.get(key);
        if (v == null) return def;
        if (!(v instanceof Boolean)) { problems.add(path + "." + key + " must be true or false"); return def; }
        return (Boolean) v;
    }
}
