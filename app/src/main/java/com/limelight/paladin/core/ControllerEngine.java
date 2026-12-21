package com.limelight.paladin.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Touch-to-input state machine for one layout. Pure Java: the Android view feeds it pointer
 * events in pixels and draws from its state; everything it sends goes to an {@link InputSink}.
 *
 * Guarantees (covered by unit tests):
 * - Every key or mouse button pressed is released exactly once (reference counted, so two
 *   fingers on buttons that share a key do not release it early).
 * - A finger keeps the binding it pressed, even if the page changes while it is held.
 * - {@link #releaseAll()} leaves nothing held on the host.
 */
public final class ControllerEngine {
    /** pointerDown result: nothing hit. */
    public static final int HIT_NONE = 0;
    /** pointerDown result: something was pressed (the view may play haptic feedback). */
    public static final int HIT_PRESS = 1;

    private final Layout layout;
    private final InputSink sink;
    private String page;

    private float offX, offY, canvasW, canvasH;
    private final Map<Layout.Element, float[]> rects = new IdentityHashMap<>();
    private float touchSlop = 12f;
    private long tapTimeoutMs = 250;

    private final Map<Integer, Pointer> pointers = new LinkedHashMap<>();
    private final Map<Integer, Integer> keyRefs = new HashMap<>();
    private final Map<Integer, Integer> mouseRefs = new HashMap<>();
    /** Toggle buttons currently latched on, with what they pressed. */
    private final Map<Layout.Element, Held> latched = new IdentityHashMap<>();
    /** Active two-finger pinch on a trackpad (one at a time). */
    private Pointer pinchA, pinchB;
    private float pinchLast;
    /** Joystick knob offsets (-1..1) for drawing. */
    private final Map<Layout.Element, float[]> knobs = new IdentityHashMap<>();

    private static final class Held {
        final int[] keys; final int mouse;
        Held(int[] keys, int mouse) { this.keys = keys; this.mouse = mouse; }
    }

    private static final class Pointer {
        final Layout.Element element;
        final float startX, startY; final long downTime;
        float lastX, lastY, accX, accY;
        boolean dragging;
        /** Trackpad finger that took part in a pinch: it sends nothing more until lifted. */
        boolean pinched;
        Held held;                                  // button
        final Set<Integer> dirKeys = new HashSet<>(); // joystick
        Pointer(Layout.Element e, float x, float y, long t) {
            element = e; startX = lastX = x; startY = lastY = y; downTime = t;
        }
    }

    public ControllerEngine(Layout layout, InputSink sink) {
        this.layout = layout;
        this.sink = sink;
        this.page = layout.pages.get(0).id;
    }

    public Layout layout() { return layout; }
    public String currentPage() { return page; }

    /** Shows another page (used by the editor). Releases everything first. Unknown ids are ignored. */
    public void setPage(String pageId) {
        if (pageId == null || layout.page(pageId) == null || pageId.equals(page)) return;
        releaseAll();
        page = pageId;
    }

    /** Topmost visible element under (x, y) in view pixels, or null (used by the editor). */
    public Layout.Element elementAt(float x, float y) { return hit(x, y); }

    /** Converts a view-pixel distance to canvas fractions {dx, dy} (used by the editor). */
    public double[] toCanvas(float dxPx, float dyPx) {
        return new double[]{canvasW > 0 ? dxPx / canvasW : 0, canvasH > 0 ? dyPx / canvasH : 0};
    }

    /** Converts a view-pixel point to canvas fractions {x, y} (used by the editor). */
    public double[] pointToCanvas(float xPx, float yPx) {
        return new double[]{canvasW > 0 ? (xPx - offX) / canvasW : 0, canvasH > 0 ? (yPx - offY) / canvasH : 0};
    }
    public List<Layout.Element> visibleElements() { return layout.visible(page); }

    public void setTouchSlop(float px) { touchSlop = Math.max(1f, px); }
    public void setTapTimeoutMs(long ms) { tapTimeoutMs = Math.max(50, ms); }

    // ---- geometry -------------------------------------------------------------------------

    /** Fits the design canvas into a pane of the given pixel size (uniform scale, centred). */
    public void setViewport(float widthPx, float heightPx) {
        if (widthPx / heightPx > layout.aspect) {
            canvasH = heightPx; canvasW = (float) (heightPx * layout.aspect);
        } else {
            canvasW = widthPx; canvasH = (float) (widthPx / layout.aspect);
        }
        offX = (widthPx - canvasW) / 2f;
        offY = (heightPx - canvasH) / 2f;
        rects.clear();
        List<Layout.Element> all = new ArrayList<>(layout.shared);
        for (Layout.Page p : layout.pages) all.addAll(p.elements);
        for (Layout.Element e : all) {
            rects.put(e, new float[]{
                    offX + (float) e.x * canvasW, offY + (float) e.y * canvasH,
                    offX + (float) (e.x + e.w) * canvasW, offY + (float) (e.y + e.h) * canvasH});
        }
    }

    /** {left, top, right, bottom} in pixels, or null before setViewport. Do not modify. */
    public float[] rect(Layout.Element e) { return rects.get(e); }

    /** Height of the fitted canvas in pixels; text sizes scale from this. */
    public float canvasHeight() { return canvasH; }

    private Layout.Element hit(float x, float y) {
        for (Layout.Element e : visibleElements()) {
            float[] r = rects.get(e);
            if (r != null && x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) return e;
        }
        return null;
    }

    // ---- state queries for drawing ----------------------------------------------------------

    public boolean isPressed(Layout.Element e) {
        if (latched.containsKey(e)) return true;
        for (Pointer p : pointers.values()) {
            if (p.element != e) continue;
            if (e.type == Layout.Type.TRACKPAD) return p.dragging;
            return true;
        }
        return e.type == Layout.Type.PAGE_SWITCH && page.equals(e.targetPage);
    }

    /** {dx, dy} of the joystick knob in -1..1 (y down), or {0,0} when idle. */
    public float[] knob(Layout.Element e) {
        float[] k = knobs.get(e);
        return k == null ? new float[]{0, 0} : k;
    }

    // ---- touch input ------------------------------------------------------------------------

    public int pointerDown(int id, float x, float y, long timeMs) {
        if (pointers.containsKey(id)) up(id, timeMs, false); // defensive: never leak a pointer
        Layout.Element e = hit(x, y);
        if (e == null) return HIT_NONE;
        // Joysticks and trackpads follow one finger at a time; a second finger on a trackpad
        // starts a pinch (mouse wheel) instead.
        if (e.type == Layout.Type.JOYSTICK || e.type == Layout.Type.TRACKPAD) {
            Pointer first = null;
            int n = 0;
            for (Pointer q : pointers.values()) if (q.element == e) { first = q; n++; }
            if (n > 0) {
                if (e.type != Layout.Type.TRACKPAD || !e.pinchZoom || n > 1 || pinchA != null || first.pinched) return HIT_NONE;
                Pointer second = new Pointer(e, x, y, timeMs);
                pointers.put(id, second);
                if (first.dragging && e.dragButton != 0) releaseMouse(e.dragButton); // stop turning the camera
                first.dragging = false;
                first.pinched = second.pinched = true;
                pinchA = first; pinchB = second;
                pinchLast = (float) Math.hypot(first.lastX - x, first.lastY - y);
                return HIT_PRESS;
            }
        }
        Pointer p = new Pointer(e, x, y, timeMs);
        pointers.put(id, p);
        switch (e.type) {
            case PAGE_SWITCH:
                if (layout.page(e.targetPage) != null) page = e.targetPage;
                return HIT_PRESS;
            case BUTTON:
                if (e.action != null) { sink.action(e.action); return HIT_PRESS; } // sends nothing to the PC
                if (!e.hasBinding()) return HIT_PRESS;
                if (e.behavior == Layout.Behavior.TOGGLE) {
                    Held h = latched.remove(e);
                    if (h != null) release(h); else latched.put(e, press(e));
                } else {
                    p.held = press(e);
                }
                return HIT_PRESS;
            case JOYSTICK:
                updateJoystick(p, x, y);
                return HIT_PRESS;
            case TRACKPAD:
                return HIT_NONE; // feedback once a drag actually starts
            default:
                return HIT_NONE;
        }
    }

    public void pointerMove(int id, float x, float y) {
        Pointer p = pointers.get(id);
        if (p == null) return;
        if (p.element.type == Layout.Type.JOYSTICK) {
            updateJoystick(p, x, y);
        } else if (p.element.type == Layout.Type.TRACKPAD) {
            Layout.Element e = p.element;
            if (p.pinched) {
                p.lastX = x; p.lastY = y;
                if (p != pinchA && p != pinchB) return;
                float d = (float) Math.hypot(pinchA.lastX - pinchB.lastX, pinchA.lastY - pinchB.lastY);
                float step = pinchStep();
                int notches = (int) ((d - pinchLast) / step);
                if (notches != 0) {
                    pinchLast += notches * step;
                    sink.scroll(e.reversePinch ? -notches : notches);
                }
                return;
            }
            if (!p.dragging) {
                if (Math.hypot(x - p.startX, y - p.startY) < touchSlop) return;
                p.dragging = true;
                p.lastX = x; p.lastY = y; // start from here so the camera does not jump
                if (e.dragButton != 0) pressMouse(e.dragButton);
                return;
            }
            p.accX += (x - p.lastX) * (float) e.sensitivity;
            p.accY += (y - p.lastY) * (float) e.sensitivity * (e.invertY ? -1f : 1f);
            p.lastX = x; p.lastY = y;
            int dx = clampShort((int) p.accX), dy = clampShort((int) p.accY);
            p.accX -= dx; p.accY -= dy;
            if (dx != 0 || dy != 0) sink.mouseMove(dx, dy);
        }
    }

    public void pointerUp(int id, long timeMs) {
        up(id, timeMs, true);
    }

    private void up(int id, long timeMs, boolean allowTap) {
        Pointer p = pointers.remove(id);
        if (p == null) return;
        Layout.Element e = p.element;
        switch (e.type) {
            case BUTTON:
                if (p.held != null) release(p.held);
                break;
            case JOYSTICK:
                for (int k : p.dirKeys) releaseKey(k);
                p.dirKeys.clear();
                knobs.remove(e);
                break;
            case TRACKPAD:
                if (p == pinchA || p == pinchB) { pinchA = pinchB = null; break; }
                if (p.pinched) break;
                if (p.dragging) {
                    if (e.dragButton != 0) releaseMouse(e.dragButton);
                } else if (allowTap && e.tapButton != 0 && timeMs - p.downTime <= tapTimeoutMs) {
                    pressMouse(e.tapButton);
                    releaseMouse(e.tapButton);
                }
                break;
            default:
                break;
        }
    }

    /** Finger travel (change in distance between the two fingers) per wheel notch. */
    private float pinchStep() { return Math.max(1f, touchSlop * 2f); }

    /** Releases everything: fingers, latched toggles, and any reference count left over. */
    public void releaseAll() {
        for (Integer id : new ArrayList<>(pointers.keySet())) up(id, 0, false);
        for (Held h : latched.values()) release(h);
        latched.clear();
        knobs.clear();
        for (Integer k : new ArrayList<>(keyRefs.keySet())) sink.key(k, false);
        keyRefs.clear();
        for (Integer b : new ArrayList<>(mouseRefs.keySet())) sink.mouseButton(b, false);
        mouseRefs.clear();
    }

    /** True if any key or mouse button is currently held on the host. */
    public boolean anythingHeld() { return !keyRefs.isEmpty() || !mouseRefs.isEmpty(); }

    // ---- internals --------------------------------------------------------------------------

    private void updateJoystick(Pointer p, float x, float y) {
        Layout.Element e = p.element;
        float[] r = rects.get(e);
        float cx = (r[0] + r[2]) / 2f, cy = (r[1] + r[3]) / 2f;
        float radius = Math.min(r[2] - r[0], r[3] - r[1]) / 2f;
        float dx = (x - cx) / radius, dy = (y - cy) / radius;
        float mag = (float) Math.hypot(dx, dy);
        float kx = dx, ky = dy;
        if (mag > 1f) { kx = dx / mag; ky = dy / mag; }
        knobs.put(e, new float[]{kx, ky});

        Set<Integer> next = new HashSet<>();
        if (mag >= e.deadzone && mag > 0f) {
            double angle = Math.atan2(-dy, dx); // 0 = right, +pi/2 = up
            if (e.directions == 4) {
                int s = Math.floorMod((int) Math.round(angle / (Math.PI / 2)), 4);
                next.add(s == 0 ? e.keyRight : s == 1 ? e.keyUp : s == 2 ? e.keyLeft : e.keyDown);
            } else {
                int s = Math.floorMod((int) Math.round(angle / (Math.PI / 4)), 8);
                if (s == 7 || s == 0 || s == 1) next.add(e.keyRight);
                if (s >= 1 && s <= 3) next.add(e.keyUp);
                if (s >= 3 && s <= 5) next.add(e.keyLeft);
                if (s >= 5 && s <= 7) next.add(e.keyDown);
            }
        }
        for (Integer k : new ArrayList<>(p.dirKeys)) if (!next.contains(k)) { releaseKey(k); p.dirKeys.remove(k); }
        for (Integer k : next) if (p.dirKeys.add(k)) pressKey(k);
    }

    private Held press(Layout.Element e) {
        for (int k : e.keys) pressKey(k);
        if (e.mouseButton != 0) pressMouse(e.mouseButton);
        return new Held(e.keys.clone(), e.mouseButton);
    }

    private void release(Held h) {
        if (h.mouse != 0) releaseMouse(h.mouse);
        for (int i = h.keys.length - 1; i >= 0; i--) releaseKey(h.keys[i]);
    }

    private void pressKey(int k) {
        int n = keyRefs.getOrDefault(k, 0);
        if (n == 0) sink.key(k, true);
        keyRefs.put(k, n + 1);
    }

    private void releaseKey(int k) {
        Integer n = keyRefs.get(k);
        if (n == null) return;
        if (n <= 1) { keyRefs.remove(k); sink.key(k, false); } else keyRefs.put(k, n - 1);
    }

    private void pressMouse(int b) {
        int n = mouseRefs.getOrDefault(b, 0);
        if (n == 0) sink.mouseButton(b, true);
        mouseRefs.put(b, n + 1);
    }

    private void releaseMouse(int b) {
        Integer n = mouseRefs.get(b);
        if (n == null) return;
        if (n <= 1) { mouseRefs.remove(b); sink.mouseButton(b, false); } else mouseRefs.put(b, n - 1);
    }

    private static int clampShort(int v) { return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v)); }
}
