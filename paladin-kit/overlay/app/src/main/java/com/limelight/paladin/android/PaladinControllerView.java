package com.limelight.paladin.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.limelight.paladin.core.ControllerEngine;
import com.limelight.paladin.core.Layout;
import com.limelight.paladin.core.Theme;

import java.util.List;

/**
 * Draws a layout and forwards touches to {@link ControllerEngine}. Holds no input state of
 * its own; anything that could leave a key held calls {@link ControllerEngine#releaseAll()}.
 */
public final class PaladinControllerView extends View {
    private ControllerEngine engine;
    private final boolean haptics;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final IconStore icons;

    public PaladinControllerView(Context context, ControllerEngine engine, boolean haptics) {
        super(context);
        this.engine = engine;
        this.haptics = haptics;
        this.icons = new IconStore(context);
        setFocusable(false);
        setClickable(true);
        setHapticFeedbackEnabled(true);
        setContentDescription("Paladin Fold touch controller");
        engine.setTouchSlop(ViewConfiguration.get(context).getScaledTouchSlop());
        engine.setTapTimeoutMs(ViewConfiguration.getTapTimeout() + 150);
    }

    public void releaseAll() {
        engine.releaseAll();
        invalidate();
    }

    // ---- editor support -------------------------------------------------------------------

    /** Edit mode: touches go here instead of to the engine, and drawOverlay runs after the layout. */
    public interface EditHooks {
        boolean onTouch(MotionEvent e);
        void drawOverlay(Canvas c);
    }

    /** Called when the user holds the pencil button (top-right corner) to start editing. */
    public interface Listener {
        void onEditRequested();
    }

    private EditHooks editHooks;
    private Listener listener;
    private static final long EDIT_HOLD_MS = 700;
    private boolean pencilDown;
    private final Runnable editHold = () -> {
        if (pencilDown && listener != null) {
            pencilDown = false;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            listener.onEditRequested();
        }
    };

    public void setListener(Listener l) { listener = l; }

    public void setEditHooks(EditHooks hooks) {
        engine.releaseAll();
        editHooks = hooks;
        pencilDown = false;
        removeCallbacks(editHold);
        invalidate();
    }

    public ControllerEngine engine() { return engine; }

    /** Swaps the layout being drawn (the editor does this after every change). */
    public void setEngine(ControllerEngine e) {
        engine.releaseAll();
        String page = engine.currentPage();
        engine = e;
        engine.setTouchSlop(ViewConfiguration.get(getContext()).getScaledTouchSlop());
        engine.setTapTimeoutMs(ViewConfiguration.getTapTimeout() + 150);
        engine.setPage(page);
        if (getWidth() > 0 && getHeight() > 0) engine.setViewport(getWidth(), getHeight());
        invalidate();
    }

    /** {cx, cy, radius} of the pencil button in view pixels. */
    private float[] pencil() {
        float r = Math.max(getResources().getDisplayMetrics().density * 16f, getHeight() * 0.04f);
        return new float[]{getWidth() - r * 1.5f, r * 1.5f, r};
    }

    private boolean inPencil(float x, float y) {
        float[] p = pencil();
        float dx = x - p[0], dy = y - p[1];
        return dx * dx + dy * dy <= (p[2] * 1.6f) * (p[2] * 1.6f);
    }

    // ---- lifecycle safety ---------------------------------------------------------------------

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        engine.releaseAll(); // element positions change; never keep a key held across that
        if (w > 0 && h > 0) engine.setViewport(w, h);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) releaseAll();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) releaseAll();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(editHold);
        engine.releaseAll();
        icons.clear();
        super.onDetachedFromWindow();
    }

    // ---- touch ----------------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (getWidth() == 0 || getHeight() == 0) return false;
        if (editHooks != null) {
            boolean handled = editHooks.onTouch(e);
            invalidate();
            return handled;
        }
        int action = e.getActionMasked();
        // Hold the pencil (empty top-right corner) to open the editor. Never steals a touch that
        // lands on an element, and the touch is not sent to the PC.
        if (action == MotionEvent.ACTION_DOWN && listener != null && inPencil(e.getX(), e.getY())
                && engine.elementAt(e.getX(), e.getY()) == null) {
            pencilDown = true;
            postDelayed(editHold, EDIT_HOLD_MS);
            invalidate();
            return true;
        }
        if (pencilDown) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || (action == MotionEvent.ACTION_MOVE && !inPencil(e.getX(), e.getY()))) {
                pencilDown = false;
                removeCallbacks(editHold);
                invalidate();
            }
            return true;
        }
        int index = e.getActionIndex();
        long t = e.getEventTime();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (engine.pointerDown(e.getPointerId(index), e.getX(index), e.getY(index), t) == ControllerEngine.HIT_PRESS && haptics) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    engine.pointerMove(e.getPointerId(i), e.getX(i), e.getY(i));
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                engine.pointerUp(e.getPointerId(index), t);
                break;
            case MotionEvent.ACTION_UP:
                engine.pointerUp(e.getPointerId(index), t);
                // Last finger lifted: anything still held is a bug, so clear it.
                if (engine.anythingHeld()) engine.releaseAll();
                performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
                engine.releaseAll();
                break;
            default:
                return true;
        }
        invalidate();
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    // ---- drawing --------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        Theme t = engine.layout().theme;
        c.drawColor(t.background);
        float stroke = Math.max(1.5f, engine.canvasHeight() * 0.005f);
        List<Layout.Element> els = engine.visibleElements();
        for (int i = els.size() - 1; i >= 0; i--) { // shared elements underneath page elements
            Layout.Element e = els.get(i);
            float[] r = engine.rect(e);
            if (r == null) continue;
            switch (e.type) {
                case JOYSTICK: drawJoystick(c, e, r, t, stroke); break;
                case TRACKPAD: drawTrackpad(c, e, r, t, stroke); break;
                default: drawButton(c, e, r, t, stroke); break;
            }
        }
        if (editHooks != null) {
            editHooks.drawOverlay(c);
        } else if (listener != null) {
            float[] p = pencil();
            rf.set(p[0] - p[2], p[1] - p[2], p[0] + p[2], p[1] + p[2]);
            fillStroke(c, rf, true, 0, pencilDown ? t.pressedFill : t.utilityFill, t.utilityBorder, stroke, pencilDown ? 1.0 : 0.45);
            text(c, "\u270E", p[0], p[1], p[2] * 1.1f, p[2] * 1.6f, t.accent, pencilDown ? 1.0 : 0.6);
        }
    }

    private void drawButton(Canvas c, Layout.Element e, float[] r, Theme t, float stroke) {
        boolean pressed = engine.isPressed(e);
        int fill, border, text;
        if ("ability".equals(e.style)) { fill = t.abilityFill; border = t.abilityBorder; text = t.text; }
        else if ("tab".equals(e.style)) { fill = t.tabFill; border = t.utilityBorder; text = t.accent; }
        else if ("pad".equals(e.style)) { fill = t.padFill; border = t.padBorder; text = t.accent; }
        else { fill = t.utilityFill; border = t.utilityBorder; text = t.accent; }
        if (e.fill != null) fill = e.fill;
        if (e.border != null) border = e.border;
        if (e.textColor != null) text = e.textColor;
        if (pressed) fill = e.type == Layout.Type.PAGE_SWITCH ? t.tabActiveFill : t.pressedFill;

        float w = r[2] - r[0], h = r[3] - r[1];
        float inset = stroke / 2f;
        rf.set(r[0] + inset, r[1] + inset, r[2] - inset, r[3] - inset);
        Bitmap icon = icons.get(e.icon);
        if (icon != null) {
            shape(c, e, rf, fill, border, stroke, Math.min(w, h) * 0.14f);
            // Keep the icon's aspect ratio: fit it inside the button, centred.
            float iw = rf.width(), ih = rf.height();
            float scale = Math.min(iw / icon.getWidth(), ih / icon.getHeight());
            float dw = icon.getWidth() * scale, dh = icon.getHeight() * scale;
            float cxi = rf.centerX(), cyi = rf.centerY();
            rf.set(cxi - dw / 2f, cyi - dh / 2f, cxi + dw / 2f, cyi + dh / 2f);
            drawIconButton(c, e, icon, pressed, border, text, stroke, Math.min(dw, dh) * 0.14f, dh, t);
            return;
        }
        shape(c, e, rf, fill, border, stroke, Math.min(w, h) * 0.14f);

        float cx = (r[0] + r[2]) / 2f;
        float maxW = w * 0.88f;
        if (e.symbol != null && !e.symbol.isEmpty() && h > 0) {
            text(c, e.symbol, cx, r[1] + h * 0.40f, h * 0.36f, maxW, border, e.opacity);
            text(c, e.label, cx, r[1] + h * 0.78f, h * 0.20f, maxW, text, e.opacity);
        } else {
            text(c, e.label, cx, (r[1] + r[3]) / 2f, h * 0.42f, maxW, text, e.opacity);
        }
    }

    /** Icon fills the button; label (if any) sits in a dark band at the bottom. Uses rf. */
    private void drawIconButton(Canvas c, Layout.Element e, Bitmap icon, boolean pressed, int border, int text,
                                float stroke, float radius, float h, Theme t) {
        boolean circle = "circle".equals(e.shape);
        if (circle) {
            float s = Math.min(rf.width(), rf.height()) / 2f, cx = rf.centerX(), cy = rf.centerY();
            rf.set(cx - s, cy - s, cx + s, cy + s);
        }
        float r = "rect".equals(e.shape) ? 0 : radius;
        clip.reset();
        if (circle) clip.addOval(rf, Path.Direction.CW); else clip.addRoundRect(rf, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        bitmapPaint.setAlpha((int) Math.round(255 * e.opacity));
        c.drawBitmap(icon, null, rf, bitmapPaint);
        paint.setStyle(Paint.Style.FILL);
        if (pressed) {
            paint.setColor((t.pressedFill & 0x00FFFFFF) | 0x99000000);
            c.drawRect(rf, paint);
        }
        if (e.label != null && !e.label.isEmpty()) {
            float band = h * 0.26f;
            paint.setColor(0xAA000000);
            c.drawRect(rf.left, rf.bottom - band, rf.right, rf.bottom, paint);
            text(c, e.label, rf.centerX(), rf.bottom - band / 2f, band * 0.68f, rf.width() * 0.9f, text, e.opacity);
        }
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(pressed ? stroke * 2f : stroke);
        paint.setColor(withOpacity(pressed ? t.accent : border, e.opacity));
        if (circle) c.drawOval(rf, paint); else c.drawRoundRect(rf, r, r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawJoystick(Canvas c, Layout.Element e, float[] r, Theme t, float stroke) {
        float cx = (r[0] + r[2]) / 2f, cy = (r[1] + r[3]) / 2f;
        float radius = Math.min(r[2] - r[0], r[3] - r[1]) / 2f - stroke;
        int fill = e.fill != null ? e.fill : t.padFill;
        int border = e.border != null ? e.border : t.padBorder;
        rf.set(cx - radius, cy - radius, cx + radius, cy + radius);
        fillStroke(c, rf, true, 0, fill, border, stroke * 1.4f, e.opacity);

        float a = radius * 0.72f, size = radius * 0.16f;
        text(c, "▲", cx, cy - a, size, size * 2, border, e.opacity);
        text(c, "▼", cx, cy + a, size, size * 2, border, e.opacity);
        text(c, "◀", cx - a, cy, size, size * 2, border, e.opacity);
        text(c, "▶", cx + a, cy, size, size * 2, border, e.opacity);

        float knobR = radius * 0.36f;
        float[] k = engine.knob(e);
        float kx = cx + k[0] * (radius - knobR), ky = cy + k[1] * (radius - knobR);
        rf.set(kx - knobR, ky - knobR, kx + knobR, ky + knobR);
        fillStroke(c, rf, true, 0, t.knob, border, stroke, e.opacity);
    }

    private void drawTrackpad(Canvas c, Layout.Element e, float[] r, Theme t, float stroke) {
        boolean active = engine.isPressed(e);
        int fill = active ? t.pressedFill : (e.fill != null ? e.fill : t.padFill);
        int border = e.border != null ? e.border : t.padBorder;
        int text = e.textColor != null ? e.textColor : t.accent;
        float w = r[2] - r[0], h = r[3] - r[1];
        float inset = stroke;
        rf.set(r[0] + inset, r[1] + inset, r[2] - inset, r[3] - inset);
        fillStroke(c, rf, false, Math.min(w, h) * 0.08f, fill, border, stroke * 1.4f, e.opacity);
        float cx = (r[0] + r[2]) / 2f;
        String sym = e.symbol != null ? e.symbol : "◉";
        text(c, sym, cx, r[1] + h * 0.42f, h * 0.26f, w * 0.8f, border, e.opacity);
        text(c, e.label, cx, r[1] + h * 0.72f, h * 0.11f, w * 0.8f, text, e.opacity);
    }

    private void shape(Canvas c, Layout.Element e, RectF box, int fill, int border, float stroke, float radius) {
        if ("circle".equals(e.shape)) {
            float s = Math.min(box.width(), box.height()) / 2f;
            float cx = box.centerX(), cy = box.centerY();
            box.set(cx - s, cy - s, cx + s, cy + s);
            fillStroke(c, box, true, 0, fill, border, stroke, e.opacity);
        } else {
            fillStroke(c, box, false, "rect".equals(e.shape) ? 0 : radius, fill, border, stroke, e.opacity);
        }
    }

    private void fillStroke(Canvas c, RectF box, boolean oval, float radius, int fill, int border, float stroke, double opacity) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withOpacity(fill, opacity));
        if (oval) c.drawOval(box, paint); else c.drawRoundRect(box, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(withOpacity(border, opacity));
        if (oval) c.drawOval(box, paint); else c.drawRoundRect(box, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Draws text centred on (cx, cy), shrinking it to fit maxWidth. */
    private void text(Canvas c, String s, float cx, float cy, float size, float maxWidth, int color, double opacity) {
        if (s == null || s.isEmpty() || size <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        float measured = paint.measureText(s);
        if (measured > maxWidth && measured > 0) paint.setTextSize(size * maxWidth / measured);
        paint.setColor(withOpacity(color, opacity));
        c.drawText(s, cx, cy - (paint.descent() + paint.ascent()) / 2f, paint);
    }

    private static int withOpacity(int argb, double opacity) {
        int a = (int) Math.round(((argb >>> 24) & 0xFF) * opacity);
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
