package com.limelight.paladin.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * An editable layout: the same Map/List tree LayoutParser reads, plus the edits the in-app
 * editor needs (move, resize, add, duplicate, delete, relabel, rebind) and an undo stack.
 *
 * Editing the tree instead of the immutable {@link Layout} keeps every field the editor does
 * not know about (colours, future schema additions) exactly as the user wrote it. Callers
 * re-parse with {@link #parse()} after each edit to validate it and to get something to draw.
 * Pure Java, no Android, so it is unit tested on the desktop.
 */
public final class LayoutDocument {
    /** Smallest element side, as a fraction of the canvas. */
    public static final double MIN_SIDE = 0.03;
    /** Grid used when snapping positions and sizes. */
    public static final double GRID = 0.005;
    private static final int MAX_UNDO = 50;

    private Map<String, Object> root;
    private final List<Map<String, Object>> undo = new ArrayList<>();

    @SuppressWarnings("unchecked")
    public LayoutDocument(Object tree) {
        if (!(tree instanceof Map)) throw new IllegalArgumentException("layout must be a JSON object");
        this.root = (Map<String, Object>) copy(tree);
    }

    /** The current tree (live; do not modify it directly). */
    public Map<String, Object> tree() { return root; }

    public Layout parse() throws LayoutException { return LayoutParser.parse(root); }

    // ---- undo -----------------------------------------------------------------------------

    /** Remembers the current state; call before each user-visible change. */
    @SuppressWarnings("unchecked")
    public void checkpoint() {
        undo.add((Map<String, Object>) copy(root));
        if (undo.size() > MAX_UNDO) undo.remove(0);
    }

    public boolean canUndo() { return !undo.isEmpty(); }

    /** Swaps in a whole different layout (a template or a saved copy). Undo brings the old one back. */
    @SuppressWarnings("unchecked")
    public void replaceWith(Object tree) {
        if (!(tree instanceof Map)) throw new IllegalArgumentException("layout must be a JSON object");
        checkpoint();
        root = (Map<String, Object>) copy(tree);
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        root = undo.remove(undo.size() - 1);
        return true;
    }

    /** Drops the newest checkpoint without restoring it (an edit that changed nothing). */
    public void dropCheckpoint() {
        if (!undo.isEmpty()) undo.remove(undo.size() - 1);
    }

    // ---- pages ----------------------------------------------------------------------------

    public List<String> pageIds() {
        List<String> out = new ArrayList<>();
        for (Object p : list(root.get("pages"))) {
            Object id = map(p).get("id");
            if (id instanceof String) out.add((String) id);
        }
        return out;
    }

    public String pageLabel(String pageId) {
        Map<String, Object> p = page(pageId);
        Object l = p == null ? null : p.get("label");
        return l instanceof String ? (String) l : pageId;
    }

    // ---- element lookup -------------------------------------------------------------------

    /** The element's JSON object, or null. */
    public Map<String, Object> element(String id) {
        Ref r = find(id);
        return r == null ? null : r.element;
    }

    public boolean isShared(String id) {
        Ref r = find(id);
        return r != null && r.pageId == null;
    }

    public String type(String id) {
        Map<String, Object> e = element(id);
        Object t = e == null ? null : e.get("type");
        return t instanceof String ? ((String) t).toLowerCase(Locale.ROOT) : "";
    }

    /** {x, y, w, h} as fractions of the canvas. */
    public double[] rect(String id) {
        Map<String, Object> e = element(id);
        if (e == null) return null;
        return new double[]{d(e.get("x")), d(e.get("y")), d(e.get("w")), d(e.get("h"))};
    }

    public String str(String id, String key) {
        Map<String, Object> e = element(id);
        Object v = e == null ? null : e.get(key);
        return v instanceof String ? (String) v : null;
    }

    // ---- geometry edits -------------------------------------------------------------------

    /**
     * Moves/resizes an element. Width and height are kept between MIN_SIDE and 1, and the
     * element is pushed back inside the canvas. Values are rounded to 4 decimals so saved
     * files stay readable.
     */
    public void setRect(String id, double x, double y, double w, double h) {
        Map<String, Object> e = element(id);
        if (e == null) return;
        w = clamp(w, MIN_SIDE, 1);
        h = clamp(h, MIN_SIDE, 1);
        x = clamp(x, 0, 1 - w);
        y = clamp(y, 0, 1 - h);
        e.put("x", round4(x));
        e.put("y", round4(y));
        e.put("w", round4(w));
        e.put("h", round4(h));
    }

    public static double snap(double v) {
        return Math.round(v / GRID) * GRID;
    }

    // ---- structure edits ------------------------------------------------------------------

    /**
     * Adds an unbound ability button centred on (cx, cy) to the page (or to the shared
     * elements when pageId is null). Returns its id.
     */
    public String addButton(String pageId, double cx, double cy) {
        List<Object> target = pageId == null ? sharedList() : elementsOf(pageId);
        if (target == null) return null;
        Map<String, Object> e = new LinkedHashMap<>();
        String id = uniqueId("button");
        e.put("id", id);
        e.put("type", "button");
        e.put("style", "ability");
        e.put("label", "New");
        double w = 0.152, h = 0.2;
        e.put("x", 0.0); e.put("y", 0.0); e.put("w", w); e.put("h", h);
        target.add(e);
        setRect(id, snap(cx - w / 2), snap(cy - h / 2), w, h);
        return id;
    }

    /** Copies an element next to the original (same page) and returns the copy's id. */
    @SuppressWarnings("unchecked")
    public String duplicate(String id) {
        Ref r = find(id);
        if (r == null) return null;
        Map<String, Object> c = (Map<String, Object>) copy(r.element);
        String base = id.replaceAll("-copy\\d*$", "");
        String nid = uniqueId(base + "-copy");
        c.put("id", nid);
        r.list.add(r.index + 1, c);
        double[] rc = rect(nid);
        double dx = rc[0] + rc[2] + 0.02 <= 1 ? 0.02 : -0.02;
        double dy = rc[1] + rc[3] + 0.02 <= 1 ? 0.02 : -0.02;
        setRect(nid, rc[0] + dx, rc[1] + dy, rc[2], rc[3]);
        return nid;
    }

    public boolean delete(String id) {
        Ref r = find(id);
        if (r == null) return false;
        r.list.remove(r.index);
        return true;
    }

    // ---- property edits -------------------------------------------------------------------

    /** Sets a string property; null or "" removes optional ones (label becomes ""). */
    public void setString(String id, String key, String value) {
        Map<String, Object> e = element(id);
        if (e == null) return;
        if (value == null || value.isEmpty()) {
            if (key.equals("label")) e.put("label", ""); else e.remove(key);
        } else {
            e.put(key, value);
        }
    }

    public void setNumber(String id, String key, double value) {
        Map<String, Object> e = element(id);
        if (e != null) e.put(key, round4(value));
    }

    public void setBool(String id, String key, boolean value) {
        Map<String, Object> e = element(id);
        if (e != null) e.put(key, value);
    }

    public double number(String id, String key, double def) {
        Map<String, Object> e = element(id);
        Object v = e == null ? null : e.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : def;
    }

    public boolean bool(String id, String key, boolean def) {
        Map<String, Object> e = element(id);
        Object v = e == null ? null : e.get(key);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    /** Key names of a button's binding, in file order (empty if unbound). */
    public List<String> bindingKeys(String id) {
        List<String> out = new ArrayList<>();
        Map<String, Object> e = element(id);
        if (e == null || !(e.get("binding") instanceof Map)) return out;
        for (Object k : list(map(e.get("binding")).get("keys"))) if (k instanceof String) out.add((String) k);
        return out;
    }

    /**
     * Replaces a button's keys. An empty list removes the keys (and the whole binding if no
     * mouse button is bound). A mouse binding, if any, is kept.
     */
    public void setBindingKeys(String id, List<String> keys) {
        Map<String, Object> e = element(id);
        if (e == null) return;
        Map<String, Object> b = e.get("binding") instanceof Map ? map(e.get("binding")) : new LinkedHashMap<>();
        if (keys == null || keys.isEmpty()) {
            b.remove("keys");
        } else {
            b.remove("action");
            b.put("keys", new ArrayList<Object>(keys));
        }
        if (b.isEmpty()) e.remove("binding"); else e.put("binding", b);
    }

    /** A button's client-side action ("keyboard"), or null. */
    public String bindingAction(String id) {
        Map<String, Object> e = element(id);
        if (e == null || !(e.get("binding") instanceof Map)) return null;
        Object a = map(e.get("binding")).get("action");
        return a instanceof String ? (String) a : null;
    }

    /** Makes the button run an action (replacing its keys and mouse), or clears the action when null. */
    public void setBindingAction(String id, String action) {
        Map<String, Object> e = element(id);
        if (e == null) return;
        if (action != null) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("action", action);
            e.put("binding", b);
        } else if (e.get("binding") instanceof Map) {
            Map<String, Object> b = map(e.get("binding"));
            b.remove("action");
            if (b.isEmpty()) e.remove("binding");
        }
    }

    /** Joystick direction key ("up", "down", "left", "right"). */
    public String joystickKey(String id, String dir) {
        Map<String, Object> e = element(id);
        if (e == null || !(e.get("keys") instanceof Map)) return null;
        Object v = map(e.get("keys")).get(dir);
        return v instanceof String ? (String) v : null;
    }

    public void setJoystickKey(String id, String dir, String key) {
        Map<String, Object> e = element(id);
        if (e == null) return;
        Map<String, Object> k = e.get("keys") instanceof Map ? map(e.get("keys")) : new LinkedHashMap<>();
        k.put(dir, key);
        e.put("keys", k);
    }

    /** Human-readable binding like "Ctrl+1", or "" when unbound. */
    public static String describeKeys(List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('+');
            sb.append(pretty(k));
        }
        return sb.toString();
    }

    private static String pretty(String k) {
        String u = k.toUpperCase(Locale.ROOT);
        switch (u) {
            case "CTRL": return "Ctrl";
            case "SHIFT": return "Shift";
            case "ALT": return "Alt";
            case "MINUS": return "-";
            case "EQUALS": return "=";
            case "ESCAPE": return "Esc";
            case "SPACE": return "Space";
            default: return u;
        }
    }

    // ---- helpers --------------------------------------------------------------------------

    private static final class Ref {
        final List<Object> list; final int index; final Map<String, Object> element; final String pageId;
        Ref(List<Object> list, int index, Map<String, Object> element, String pageId) {
            this.list = list; this.index = index; this.element = element; this.pageId = pageId;
        }
    }

    private Ref find(String id) {
        if (id == null) return null;
        for (Object p : list(root.get("pages"))) {
            Map<String, Object> pm = map(p);
            List<Object> els = list(pm.get("elements"));
            for (int i = 0; i < els.size(); i++) {
                Map<String, Object> e = map(els.get(i));
                if (id.equals(e.get("id"))) return new Ref(els, i, e, String.valueOf(pm.get("id")));
            }
        }
        List<Object> shared = list(root.get("sharedElements"));
        for (int i = 0; i < shared.size(); i++) {
            Map<String, Object> e = map(shared.get(i));
            if (id.equals(e.get("id"))) return new Ref(shared, i, e, null);
        }
        return null;
    }

    private Map<String, Object> page(String pageId) {
        for (Object p : list(root.get("pages"))) {
            Map<String, Object> pm = map(p);
            if (pageId != null && pageId.equals(pm.get("id"))) return pm;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Object> elementsOf(String pageId) {
        Map<String, Object> p = page(pageId);
        if (p == null) return null;
        if (!(p.get("elements") instanceof List)) p.put("elements", new ArrayList<>());
        return (List<Object>) p.get("elements");
    }

    @SuppressWarnings("unchecked")
    private List<Object> sharedList() {
        if (!(root.get("sharedElements") instanceof List)) root.put("sharedElements", new ArrayList<>());
        return (List<Object>) root.get("sharedElements");
    }

    private String uniqueId(String base) {
        Set<String> used = new HashSet<>();
        for (Object p : list(root.get("pages"))) {
            for (Object e : list(map(p).get("elements"))) used.add(String.valueOf(map(e).get("id")));
        }
        for (Object e : list(root.get("sharedElements"))) used.add(String.valueOf(map(e).get("id")));
        base = base.replaceAll("[^A-Za-z0-9_.\\-]", "");
        if (base.isEmpty()) base = "element";
        if (base.length() > 56) base = base.substring(0, 56);
        if (!used.contains(base)) return base;
        for (int n = 2; ; n++) {
            String c = base + n;
            if (!used.contains(c)) return c;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o) {
        return o instanceof List ? (List<Object>) o : new ArrayList<>();
    }

    private static double d(Object o) { return o instanceof Number ? ((Number) o).doubleValue() : 0; }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    private static double round4(double v) { return Math.round(v * 10000.0) / 10000.0; }

    /** Deep copy of a Map/List tree; scalars are immutable and shared. */
    @SuppressWarnings("unchecked")
    public static Object copy(Object o) {
        if (o instanceof Map) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : ((Map<String, Object>) o).entrySet()) m.put(e.getKey(), copy(e.getValue()));
            return m;
        }
        if (o instanceof List) {
            List<Object> l = new ArrayList<>();
            for (Object v : (List<Object>) o) l.add(copy(v));
            return l;
        }
        return o;
    }
}
