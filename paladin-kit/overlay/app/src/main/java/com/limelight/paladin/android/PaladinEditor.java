package com.limelight.paladin.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.paladin.core.ControllerEngine;
import com.limelight.paladin.core.InputSink;
import com.limelight.paladin.core.JsonWriter;
import com.limelight.paladin.core.KeyNames;
import com.limelight.paladin.core.Layout;
import com.limelight.paladin.core.LayoutDocument;
import com.limelight.paladin.core.LayoutException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * In-app layout editor. While it runs, the controller view draws an editable copy of the
 * layout whose engine has a sink that sends nothing, so editing never types into the game.
 *
 * Tap an element to select it, drag to move, drag the corner handle to resize, tap the
 * selected element again (or "Edit") to change its label, keys, icon and look. "Save"
 * validates, backs up the old file and reloads the controller; "Cancel" throws edits away.
 */
final class PaladinEditor implements PaladinControllerView.EditHooks {
    interface Callback {
        /** The editor closed; saved says whether a new layout file was written. */
        void onEditorClosed(boolean saved);
    }

    private static final InputSink NO_INPUT = new InputSink() {
        @Override public void key(int androidKeyCode, boolean down) {}
        @Override public void mouseButton(int button, boolean down) {}
        @Override public void mouseMove(int dx, int dy) {}
    };

    private final Activity activity;
    private final FrameLayout root;
    private final PaladinControllerView view;
    private final Callback callback;
    private final LayoutDocument doc;
    private final float slop;

    private String selected;
    private String page;
    private boolean dirty;

    // touch state
    private static final int NONE = 0, MOVE = 1, RESIZE = 2;
    private int mode = NONE;
    private float downX, downY;
    private double[] startRect;
    private boolean moved, wasSelected;

    // UI
    private HorizontalScrollView bar;
    private Button pageBtn, editBtn, copyBtn, deleteBtn, undoBtn;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();

    PaladinEditor(Activity activity, FrameLayout root, PaladinControllerView view, Object tree, Callback callback) {
        this.activity = activity;
        this.root = root;
        this.view = view;
        this.callback = callback;
        this.doc = new LayoutDocument(tree);
        this.slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        this.page = view.engine().currentPage();
    }

    /** @return false if the layout could not be opened for editing. */
    boolean start() {
        if (!rebuild()) return false;
        buildBar();
        view.setEditHooks(this);
        updateBar();
        Toast.makeText(activity, "Editing layout. Nothing is sent to the PC until you tap Save.", Toast.LENGTH_SHORT).show();
        return true;
    }

    /** Removes the editor UI without saving. */
    void dismiss() {
        view.setEditHooks(null);
        if (bar != null) root.removeView(bar);
        bar = null;
    }

    /** Keeps the toolbar just above the controller. */
    void onControllerLayout(int controllerHeight, boolean visible) {
        if (bar == null) return;
        bar.setVisibility(visible ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        if (lp.bottomMargin != controllerHeight) {
            lp.bottomMargin = controllerHeight;
            bar.setLayoutParams(lp);
        }
    }

    // ---- model -> view --------------------------------------------------------------------

    /** Re-parses the document and shows it. Returns false (and undoes) if it became invalid. */
    private boolean rebuild() {
        Layout layout;
        try {
            layout = doc.parse();
        } catch (LayoutException e) {
            String msg = e.problems.isEmpty() ? e.getMessage() : e.problems.get(0);
            Toast.makeText(activity, "Not allowed: " + msg, Toast.LENGTH_LONG).show();
            if (doc.undo()) {
                try { layout = doc.parse(); } catch (LayoutException e2) { return false; }
            } else {
                return false;
            }
        }
        ControllerEngine engine = new ControllerEngine(layout, NO_INPUT);
        view.setEngine(engine);
        engine.setPage(page);
        page = engine.currentPage();
        if (selected != null && doc.element(selected) == null) selected = null;
        view.invalidate();
        return true;
    }

    private void changed() {
        dirty = true;
        rebuild();
        updateBar();
    }

    // ---- touch ----------------------------------------------------------------------------

    @Override
    public boolean onTouch(MotionEvent e) {
        ControllerEngine engine = view.engine();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                downX = e.getX(); downY = e.getY();
                moved = false;
                mode = NONE;
                if (selected != null && inHandle(downX, downY)) {
                    mode = RESIZE;
                } else {
                    Layout.Element hit = engine.elementAt(downX, downY);
                    wasSelected = hit != null && hit.id.equals(selected);
                    selected = hit == null ? null : hit.id;
                    if (hit != null) mode = MOVE;
                    updateBar();
                }
                if (mode != NONE) {
                    startRect = doc.rect(selected);
                    doc.checkpoint();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (mode == NONE || e.getPointerCount() > 1) return true;
                float dxp = e.getX() - downX, dyp = e.getY() - downY;
                if (!moved && Math.hypot(dxp, dyp) < slop) return true;
                moved = true;
                double[] d = engine.toCanvas(dxp, dyp);
                double[] r = startRect;
                if (mode == MOVE) {
                    doc.setRect(selected, LayoutDocument.snap(r[0] + d[0]), LayoutDocument.snap(r[1] + d[1]), r[2], r[3]);
                } else {
                    doc.setRect(selected, r[0], r[1], LayoutDocument.snap(r[2] + d[0]), LayoutDocument.snap(r[3] + d[1]));
                }
                rebuild();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (mode != NONE) {
                    if (moved) {
                        dirty = true;
                        updateBar();
                    } else {
                        doc.dropCheckpoint();
                        // Tapping the selected element again opens its settings.
                        if (mode == MOVE && wasSelected) editSelected();
                    }
                }
                mode = NONE;
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (mode != NONE && moved) { doc.undo(); rebuild(); }
                else if (mode != NONE) doc.dropCheckpoint();
                mode = NONE;
                return true;
            default:
                return true;
        }
    }

    private float handleSize() {
        return Math.max(activity.getResources().getDisplayMetrics().density * 22f, view.getHeight() * 0.05f);
    }

    private boolean inHandle(float x, float y) {
        float[] r = selectedRect();
        if (r == null) return false;
        float s = handleSize();
        return x >= r[2] - s && x <= r[2] + s * 0.6f && y >= r[3] - s && y <= r[3] + s * 0.6f;
    }

    private float[] selectedRect() {
        if (selected == null) return null;
        ControllerEngine engine = view.engine();
        for (Layout.Element el : engine.visibleElements()) {
            if (el.id.equals(selected)) return engine.rect(el);
        }
        return null;
    }

    // ---- drawing --------------------------------------------------------------------------

    @Override
    public void drawOverlay(Canvas c) {
        ControllerEngine engine = view.engine();
        float density = activity.getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 1.2f);
        paint.setPathEffect(new DashPathEffect(new float[]{density * 5, density * 4}, 0));
        paint.setColor(0x99FFFFFF);
        for (Layout.Element el : engine.visibleElements()) {
            float[] r = engine.rect(el);
            if (r != null) c.drawRect(r[0], r[1], r[2], r[3], paint);
        }
        paint.setPathEffect(null);

        // Key badges so remapping is visible at a glance.
        for (Layout.Element el : engine.visibleElements()) {
            if (el.type != Layout.Type.BUTTON) continue;
            float[] r = engine.rect(el);
            if (r == null) continue;
            String k = doc.bindingAction(el.id) != null ? "chat box"
                    : LayoutDocument.describeKeys(doc.bindingKeys(el.id));
            if (k.isEmpty()) k = "no key";
            badge(c, k, r[0] + density * 3, r[1] + density * 3, Math.min(r[3] - r[1], r[2] - r[0]) * 0.2f, density);
        }

        float[] s = selectedRect();
        if (s != null) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density * 3f);
            paint.setColor(0xFF4FC3F7);
            c.drawRect(s[0], s[1], s[2], s[3], paint);
            float h = handleSize() * 0.55f;
            paint.setStyle(Paint.Style.FILL);
            c.drawRect(s[2] - h, s[3] - h, s[2] + h * 0.4f, s[3] + h * 0.4f, paint);
            paint.setColor(0xFF000000);
            paint.setStrokeWidth(density * 2f);
            paint.setStyle(Paint.Style.STROKE);
            c.drawLine(s[2] - h * 0.7f, s[3] - h * 0.1f, s[2] - h * 0.1f, s[3] - h * 0.7f, paint);
        }
    }

    private void badge(Canvas c, String text, float x, float y, float size, float density) {
        size = Math.max(density * 9f, Math.min(size, density * 14f));
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.LEFT);
        float w = paint.measureText(text);
        rf.set(x, y, x + w + size * 0.6f, y + size * 1.35f);
        paint.setColor(0xCC000000);
        c.drawRoundRect(rf, size * 0.3f, size * 0.3f, paint);
        paint.setColor(0xFFFFE082);
        c.drawText(text, x + size * 0.3f, y + size * 1.05f, paint);
    }

    // ---- toolbar --------------------------------------------------------------------------

    private void buildBar() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(4);
        row.setPadding(pad, pad, pad, pad);

        button(row, "Layouts", v -> layoutsMenu());
        pageBtn = button(row, "Page", v -> nextPage());
        editBtn = button(row, "Edit", v -> editSelected());
        button(row, "Add", v -> add());
        copyBtn = button(row, "Copy", v -> duplicate());
        deleteBtn = button(row, "Delete", v -> delete());
        undoBtn = button(row, "Undo", v -> { if (doc.undo()) { dirty = true; rebuild(); updateBar(); } });
        button(row, "Save", v -> save());
        button(row, "Cancel", v -> cancel());

        bar = new HorizontalScrollView(activity);
        bar.setBackgroundColor(0xE0101010);
        bar.addView(row);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.bottomMargin = view.getHeight();
        root.addView(bar, lp);
        bar.bringToFront();
    }

    private Button button(LinearLayout row, String text, View.OnClickListener l) {
        Button b = new Button(activity);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(b, lp);
        return b;
    }

    private void updateBar() {
        if (bar == null) return;
        boolean sel = selected != null;
        editBtn.setEnabled(sel);
        copyBtn.setEnabled(sel);
        deleteBtn.setEnabled(sel);
        undoBtn.setEnabled(doc.canUndo());
        List<String> pages = doc.pageIds();
        pageBtn.setText("Page: " + doc.pageLabel(page) + (pages.size() > 1 ? "  \u25B8" : ""));
    }

    private void nextPage() {
        List<String> pages = doc.pageIds();
        if (pages.size() < 2) return;
        int i = pages.indexOf(page);
        page = pages.get((i + 1) % pages.size());
        if (selected != null && !doc.isShared(selected)) selected = null;
        rebuild();
        updateBar();
    }

    private void add() {
        doc.checkpoint();
        String id = doc.addButton(page, 0.5, 0.45);
        if (id == null) { doc.dropCheckpoint(); return; }
        selected = id;
        changed();
        editSelected();
    }

    private void duplicate() {
        if (selected == null) return;
        doc.checkpoint();
        selected = doc.duplicate(selected);
        changed();
    }

    private void delete() {
        if (selected == null) return;
        doc.checkpoint();
        doc.delete(selected);
        selected = null;
        changed();
    }

    private void save() {
        try {
            doc.parse();
        } catch (LayoutException e) {
            Toast.makeText(activity, "Cannot save: " + (e.problems.isEmpty() ? e.getMessage() : e.problems.get(0)), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            LayoutStore.save(activity, JsonWriter.write(doc.tree()));
        } catch (Exception e) {
            Toast.makeText(activity, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(activity, "Layout saved", Toast.LENGTH_SHORT).show();
        dismiss();
        callback.onEditorClosed(true);
    }

    // ---- layouts: saved copies and class templates ------------------------------------------

    private void layoutsMenu() {
        String[] items = {"Start from a class template", "Open a saved copy", "Save a copy of this layout", "Delete a saved copy"};
        new AlertDialog.Builder(activity)
                .setTitle("Layouts")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: pickAndLoad(LayoutStore.templates(activity), true); break;
                        case 1: pickAndLoad(LayoutStore.library(activity), false); break;
                        case 2: saveCopy(); break;
                        default: deleteCopy(); break;
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static String[] names(List<LayoutStore.Entry> entries) {
        String[] out = new String[entries.size()];
        for (int i = 0; i < out.length; i++) out[i] = entries.get(i).name;
        return out;
    }

    /** Loads a template or saved copy into the editor. Nothing changes on disk until Save. */
    private void pickAndLoad(final List<LayoutStore.Entry> entries, final boolean template) {
        if (entries.isEmpty()) {
            Toast.makeText(activity, template ? "No templates in this build" : "No saved copies yet. Use \"Save a copy\" first.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(template ? "Class templates" : "Saved copies")
                .setItems(names(entries), (d, which) -> {
                    LayoutStore.Entry e = entries.get(which);
                    try {
                        Object tree = template ? LayoutStore.templateTree(activity, e.file) : LayoutStore.libraryTree(activity, e.file);
                        new LayoutDocument(tree).parse(); // refuse a broken file before touching the editor
                        doc.replaceWith(tree);
                    } catch (Exception ex) {
                        Toast.makeText(activity, "Cannot open " + e.name + ": " + ex.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }
                    selected = null;
                    page = null;
                    changed();
                    Toast.makeText(activity, "Loaded " + e.name + ". Save to use it, or Undo to go back.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Back", null)
                .show();
    }

    @SuppressWarnings("unchecked")
    private void saveCopy() {
        try {
            doc.parse();
        } catch (LayoutException e) {
            Toast.makeText(activity, "Cannot save: " + (e.problems.isEmpty() ? e.getMessage() : e.problems.get(0)), Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), 0);
        Object current = doc.tree().get("name");
        final EditText name = textField(form, "Name for the copy", current instanceof String ? (String) current : "My layout");
        new AlertDialog.Builder(activity)
                .setTitle("Save a copy")
                .setView(form)
                .setPositiveButton("Save copy", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (n.isEmpty()) n = "My layout";
                    java.util.Map<String, Object> copy = (java.util.Map<String, Object>) LayoutDocument.copy(doc.tree());
                    copy.put("name", n);
                    try {
                        LayoutStore.saveCopy(activity, n, JsonWriter.write(copy));
                        Toast.makeText(activity, "Saved a copy: " + n, Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(activity, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteCopy() {
        final List<LayoutStore.Entry> entries = LayoutStore.library(activity);
        if (entries.isEmpty()) {
            Toast.makeText(activity, "No saved copies", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Delete which copy?")
                .setItems(names(entries), (d, which) -> {
                    final LayoutStore.Entry e = entries.get(which);
                    new AlertDialog.Builder(activity)
                            .setTitle("Delete " + e.name + "?")
                            .setMessage("This removes the saved copy. The layout you are using is not affected.")
                            .setPositiveButton("Delete", (d2, w2) -> Toast.makeText(activity,
                                    LayoutStore.deleteCopy(activity, e.file) ? "Deleted " + e.name : "Could not delete " + e.name,
                                    Toast.LENGTH_SHORT).show())
                            .setNegativeButton("Keep", null)
                            .show();
                })
                .setNegativeButton("Back", null)
                .show();
    }

    private void cancel() {
        if (!dirty) { dismiss(); callback.onEditorClosed(false); return; }
        new AlertDialog.Builder(activity)
                .setTitle("Discard changes?")
                .setMessage("Your edits to this layout will be lost.")
                .setPositiveButton("Discard", (d, w) -> { dismiss(); callback.onEditorClosed(false); })
                .setNegativeButton("Keep editing", null)
                .show();
    }

    // ---- property sheet -------------------------------------------------------------------

    private static final String NONE_LABEL = "(none)";
    private static final String CHAT_LABEL = "\u2328 Chat box (type a message)";

    private void editSelected() {
        if (selected == null) return;
        final String id = selected;
        String type = doc.type(id);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        form.setPadding(pad, dp(8), pad, 0);

        final EditText label = type.equals("joystick") ? null : textField(form, "Label", doc.str(id, "label"));
        final Runnable apply;

        switch (type) {
            case "button": {
                List<String> keys = doc.bindingKeys(id);
                boolean ctrl = false, shift = false, alt = false;
                String main = null;
                for (String k : keys) {
                    int code = KeyNames.code(k);
                    if (KeyNames.isCtrl(code)) ctrl = true;
                    else if (KeyNames.isShift(code)) shift = true;
                    else if (KeyNames.isAlt(code)) alt = true;
                    else if (main == null) main = KeyNames.name(code);
                }
                caption(form, "Key sent to the PC");
                LinearLayout mods = new LinearLayout(activity);
                mods.setOrientation(LinearLayout.HORIZONTAL);
                final CheckBox cCtrl = check(mods, "Ctrl", ctrl);
                final CheckBox cShift = check(mods, "Shift", shift);
                final CheckBox cAlt = check(mods, "Alt", alt);
                form.addView(mods);
                List<String> keyList = keyChoices();
                keyList.add(1, CHAT_LABEL);
                boolean isChat = doc.bindingAction(id) != null;
                final Spinner key = spinner(form, keyList, isChat ? CHAT_LABEL : main == null ? NONE_LABEL : main);
                caption(form, "Icon");
                List<String> icons = new ArrayList<>();
                icons.add(NONE_LABEL);
                icons.addAll(IconStore.list(activity));
                String icon = doc.str(id, "icon");
                if (icon != null && !icons.contains(icon)) icons.add(icon);
                final Spinner iconSp = spinner(form, icons, icon == null ? NONE_LABEL : icon);
                caption(form, "Style");
                final Spinner style = spinner(form, Arrays.asList("ability", "utility"), orDefault(doc.str(id, "style"), "utility"));
                caption(form, "Shape");
                final Spinner shape = spinner(form, Arrays.asList("rounded", "rect", "circle"), orDefault(doc.str(id, "shape"), "rounded"));
                caption(form, "Behaviour");
                final Spinner behavior = spinner(form, Arrays.asList("momentary", "toggle"), orDefault(doc.str(id, "behavior"), "momentary"));
                apply = () -> {
                    List<String> nk = new ArrayList<>();
                    if (cCtrl.isChecked()) nk.add("CTRL");
                    if (cShift.isChecked()) nk.add("SHIFT");
                    if (cAlt.isChecked()) nk.add("ALT");
                    String m = (String) key.getSelectedItem();
                    if (CHAT_LABEL.equals(m)) {
                        doc.setBindingAction(id, "keyboard");
                    } else {
                        doc.setBindingAction(id, null);
                        if (!NONE_LABEL.equals(m)) nk.add(m);
                        doc.setBindingKeys(id, nk);
                    }
                    String ic = (String) iconSp.getSelectedItem();
                    doc.setString(id, "icon", NONE_LABEL.equals(ic) ? null : ic);
                    doc.setString(id, "style", (String) style.getSelectedItem());
                    doc.setString(id, "shape", (String) shape.getSelectedItem());
                    String b = (String) behavior.getSelectedItem();
                    doc.setString(id, "behavior", "momentary".equals(b) ? null : b);
                };
                break;
            }
            case "page_switch": {
                caption(form, "Switches to page");
                final List<String> pages = doc.pageIds();
                List<String> names = new ArrayList<>();
                for (String p : pages) names.add(doc.pageLabel(p) + "  (" + p + ")");
                String target = doc.str(id, "target");
                int idx = Math.max(0, pages.indexOf(target));
                final Spinner sp = spinner(form, names, names.isEmpty() ? null : names.get(idx));
                apply = () -> {
                    int i = sp.getSelectedItemPosition();
                    if (i >= 0 && i < pages.size()) doc.setString(id, "target", pages.get(i));
                };
                break;
            }
            case "joystick": {
                final String[] dirs = {"up", "down", "left", "right"};
                final Spinner[] sps = new Spinner[4];
                List<String> choices = keyChoices();
                choices.remove(NONE_LABEL);
                for (int i = 0; i < 4; i++) {
                    caption(form, "Key for " + dirs[i]);
                    String k = doc.joystickKey(id, dirs[i]);
                    sps[i] = spinner(form, choices, k == null ? null : KeyNames.name(KeyNames.code(k)));
                }
                apply = () -> {
                    for (int i = 0; i < 4; i++) doc.setJoystickKey(id, dirs[i], (String) sps[i].getSelectedItem());
                };
                break;
            }
            case "trackpad": {
                final EditText sens = textField(form, "Sensitivity (0.1 to 10)",
                        trimNumber(doc.number(id, "sensitivity", 1.0)));
                sens.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                final CheckBox inv = check(form, "Invert up/down", doc.bool(id, "invertY", false));
                final CheckBox pinch = check(form, "Two-finger pinch zooms (mouse wheel)", doc.bool(id, "pinchZoom", true));
                final CheckBox revPinch = check(form, "Reverse pinch direction", doc.bool(id, "reversePinch", false));
                apply = () -> {
                    try {
                        double v = Double.parseDouble(sens.getText().toString().trim());
                        doc.setNumber(id, "sensitivity", Math.max(0.1, Math.min(10, v)));
                    } catch (NumberFormatException ignored) {
                        Toast.makeText(activity, "Sensitivity must be a number; kept the old value", Toast.LENGTH_SHORT).show();
                    }
                    doc.setBool(id, "invertY", inv.isChecked());
                    doc.setBool(id, "pinchZoom", pinch.isChecked());
                    doc.setBool(id, "reversePinch", revPinch.isChecked());
                };
                break;
            }
            default:
                apply = () -> {};
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(form);
        String title = (doc.isShared(id) ? "All pages" : doc.pageLabel(page)) + " \u2022 " + id;
        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton("OK", (d, w) -> {
                    doc.checkpoint();
                    if (label != null) doc.setString(id, "label", label.getText().toString().trim());
                    apply.run();
                    changed();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Key names for pickers: letters, digits, F-keys, then the rest alphabetically. */
    private static List<String> keyChoices() {
        List<String> letters = new ArrayList<>(), digits = new ArrayList<>(), fkeys = new ArrayList<>(), rest = new ArrayList<>();
        for (String k : KeyNames.all().keySet()) {
            int code = KeyNames.code(k);
            if (KeyNames.isModifier(code)) continue;
            if (!KeyNames.name(code).equals(k)) continue; // skip aliases
            if (k.length() == 1 && Character.isLetter(k.charAt(0))) letters.add(k);
            else if (k.length() == 1) digits.add(k);
            else if (k.matches("F\\d+")) fkeys.add(k);
            else rest.add(k);
        }
        Collections.sort(letters);
        Collections.sort(digits);
        Collections.sort(fkeys, (a, b) -> Integer.parseInt(a.substring(1)) - Integer.parseInt(b.substring(1)));
        Collections.sort(rest);
        List<String> out = new ArrayList<>();
        out.add(NONE_LABEL);
        out.addAll(digits);
        out.addAll(letters);
        out.addAll(fkeys);
        out.addAll(rest);
        return out;
    }

    // ---- small UI helpers -----------------------------------------------------------------

    private void caption(LinearLayout parent, String text) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(0, dp(10), 0, dp(2));
        parent.addView(t);
    }

    private EditText textField(LinearLayout parent, String caption, String value) {
        caption(parent, caption);
        EditText e = new EditText(activity);
        e.setSingleLine(true);
        e.setText(value == null ? "" : value);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(e);
        return e;
    }

    private CheckBox check(LinearLayout parent, String text, boolean on) {
        CheckBox c = new CheckBox(activity);
        c.setText(text);
        c.setChecked(on);
        c.setPadding(0, 0, dp(12), 0);
        parent.addView(c);
        return c;
    }

    private Spinner spinner(LinearLayout parent, List<String> items, String selectedItem) {
        Spinner s = new Spinner(activity);
        ArrayAdapter<String> a = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        int i = selectedItem == null ? -1 : items.indexOf(selectedItem);
        if (i >= 0) s.setSelection(i);
        parent.addView(s);
        return s;
    }

    private static String orDefault(String v, String def) { return v == null ? def : v.toLowerCase(Locale.ROOT); }

    private static String trimNumber(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
