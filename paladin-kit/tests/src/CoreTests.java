import com.limelight.paladin.core.ControllerEngine;
import com.limelight.paladin.core.InputSink;
import com.limelight.paladin.core.JsonWriter;
import com.limelight.paladin.core.KeyNames;
import com.limelight.paladin.core.Layout;
import com.limelight.paladin.core.LayoutDocument;
import com.limelight.paladin.core.LayoutException;
import com.limelight.paladin.core.LayoutParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Desktop unit tests for the controller core. Run with tests/run_tests.sh. */
public final class CoreTests {
    static int passed, failed;
    static String layoutsDir;

    public static void main(String[] args) throws Exception {
        layoutsDir = args[0];
        run("template paladin parses", CoreTests::templatePaladin);
        run("template blank parses", CoreTests::templateBlank);
        run("every class template parses", CoreTests::classTemplates);
        run("switching layouts can be undone", CoreTests::replaceLayout);
        run("modifiers ordered first", CoreTests::modifierOrder);
        run("rejects wrong schemaVersion", CoreTests::badVersion);
        run("collects all problems", CoreTests::manyProblems);
        run("rejects Ctrl+Alt+Shift", CoreTests::reservedCombo);
        run("rejects unknown page target", CoreTests::unknownTarget);
        run("icon names cannot leave the icon folder", CoreTests::iconNames);
        run("uniform viewport fit", CoreTests::viewport);
        run("tap sends one down and one up", CoreTests::tapButton);
        run("combo press/release order", CoreTests::comboOrder);
        run("shared key reference counting", CoreTests::refCount);
        run("page change keeps held binding", CoreTests::pageChangeWhileHeld);
        run("joystick 8-way", CoreTests::joystick8);
        run("joystick 4-way", CoreTests::joystick4);
        run("joystick deadzone", CoreTests::joystickDeadzone);
        run("trackpad drag holds right mouse", CoreTests::trackpadDrag);
        run("trackpad tap and releaseAll", CoreTests::trackpadTap);
        run("toggle behaviour", CoreTests::toggle);
        run("releaseAll clears everything", CoreTests::releaseAll);
        run("second finger ignored on joystick", CoreTests::joystickSingleFinger);
        run("fuzz: input always balanced", CoreTests::fuzz);
        run("editor: move and resize stay inside the canvas", CoreTests::editRect);
        run("editor: add, duplicate, delete", CoreTests::editStructure);
        run("editor: rebind keys and icon", CoreTests::editBinding);
        run("chat box action button", CoreTests::chatAction);
        run("trackpad pinch sends the mouse wheel", CoreTests::pinchZoom);
        run("editor: undo restores", CoreTests::editUndo);
        run("editor: saved JSON round-trips", CoreTests::editRoundTrip);
        run("editor: page switch and hit test", CoreTests::editEngineHelpers);
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    interface T { void run() throws Exception; }

    static void run(String name, T t) {
        try { t.run(); passed++; System.out.println("PASS " + name); }
        catch (Throwable e) { failed++; System.out.println("FAIL " + name + ": " + e); }
    }

    static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
    static <X> void eq(X expected, X actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + ": expected " + expected + " but got " + actual);
        }
    }

    // ---- helpers ----------------------------------------------------------------------------

    static Object read(String file) throws Exception {
        return TestJson.parse(new String(Files.readAllBytes(Paths.get(layoutsDir, file)), StandardCharsets.UTF_8));
    }

    static Layout parse(String json) throws LayoutException { return LayoutParser.parse(TestJson.parse(json)); }

    /** Records events and fails on any double press or release without press. */
    static class Sink implements InputSink {
        final List<String> log = new ArrayList<>();
        final Map<String, Boolean> down = new HashMap<>();
        int moveX, moveY;
        public void key(int k, boolean d) { record("K:" + KeyNames.name(k), d); }
        public void mouseButton(int b, boolean d) { record("M:" + b, d); }
        public void mouseMove(int dx, int dy) { moveX += dx; moveY += dy; }
        void record(String id, boolean d) {
            boolean was = down.getOrDefault(id, false);
            if (d == was) throw new AssertionError((d ? "double press " : "release without press ") + id + " log=" + log);
            down.put(id, d);
            log.add((d ? "+" : "-") + id.substring(2));
        }
        boolean balanced() { return !down.containsValue(true); }
    }

    static final String MINI_HEAD = "{\"schemaVersion\":1,\"id\":\"t\",\"aspect\":2.0,";

    /** 2:1 canvas. Buttons on the top row, joystick bottom-left, trackpad bottom-right. */
    static String mini(String extraShared) {
        return MINI_HEAD + "\"sharedElements\":["
                + "{\"id\":\"tabA\",\"type\":\"page_switch\",\"target\":\"a\",\"x\":0.0,\"y\":0.0,\"w\":0.1,\"h\":0.2},"
                + "{\"id\":\"tabB\",\"type\":\"page_switch\",\"target\":\"b\",\"x\":0.1,\"y\":0.0,\"w\":0.1,\"h\":0.2},"
                + "{\"id\":\"stick\",\"type\":\"joystick\",\"keys\":{\"up\":\"W\",\"down\":\"S\",\"left\":\"A\",\"right\":\"D\"},\"deadzone\":0.2,\"x\":0.0,\"y\":0.5,\"w\":0.25,\"h\":0.5},"
                + "{\"id\":\"pad\",\"type\":\"trackpad\",\"dragButton\":\"RIGHT\",\"tapButton\":\"LEFT\",\"sensitivity\":2.0,\"x\":0.5,\"y\":0.5,\"w\":0.5,\"h\":0.5}"
                + extraShared + "],"
                + "\"pages\":["
                + "{\"id\":\"a\",\"elements\":[{\"id\":\"a1\",\"type\":\"button\",\"binding\":{\"keys\":[\"1\"]},\"x\":0.3,\"y\":0.0,\"w\":0.1,\"h\":0.2}]},"
                + "{\"id\":\"b\",\"elements\":[{\"id\":\"b1\",\"type\":\"button\",\"binding\":{\"keys\":[\"CTRL\",\"1\"]},\"x\":0.3,\"y\":0.0,\"w\":0.1,\"h\":0.2}]}"
                + "]}";
    }

    /** Engine with a 1000x500 viewport, so canvas fraction f maps to pixels f*1000, f*500. */
    static ControllerEngine engine(Layout l, Sink s) {
        ControllerEngine e = new ControllerEngine(l, s);
        e.setViewport(1000, 500);
        e.setTouchSlop(10);
        return e;
    }

    // ---- editor -----------------------------------------------------------------------------

    static void editRect() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        d.setRect("a1", 0.95, -0.2, 0.1, 0.2);          // pushed back inside
        double[] r = d.rect("a1");
        check(Math.abs(r[0] - 0.9) < 1e-9 && r[1] == 0.0, "clamped position " + Arrays.toString(r));
        d.setRect("a1", 0.2, 0.2, 0.001, 5);             // min side, max side
        r = d.rect("a1");
        check(r[2] == LayoutDocument.MIN_SIDE && r[3] == 1.0 && r[1] == 0.0, "clamped size " + Arrays.toString(r));
        d.setRect("a1", 0.123456, 0.1, 0.1, 0.1);
        eq(0.1235, d.rect("a1")[0], "rounded to 4 decimals");
        check(Math.abs(LayoutDocument.snap(0.1234) - 0.125) < 1e-9, "snap to grid");
        d.parse();
    }

    static void editStructure() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        String id = d.addButton("a", 0.5, 0.5);
        check(id != null && !d.isShared(id), "added to page a");
        String dup = d.duplicate(id);
        check(!dup.equals(id) && d.element(dup) != null, "duplicate has new id");
        String dup2 = d.duplicate(dup);
        check(!dup2.equals(dup) && !dup2.equals(id), "duplicate of duplicate unique: " + dup2);
        String sharedDup = d.duplicate("stick");
        check(d.isShared(sharedDup), "duplicate stays shared");
        Layout l = d.parse();
        eq(4, l.page("a").elements.size(), "page a elements");
        check(d.delete(dup), "deleted");
        check(d.element(dup) == null, "gone");
        check(!d.delete("nope"), "unknown id");
        d.parse();
    }

    static void editBinding() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        d.setBindingKeys("a1", Arrays.asList("CTRL", "W"));
        d.setString("a1", "icon", "judgement.png");
        d.setString("a1", "label", "Judge");
        Layout l = d.parse();
        Layout.Element a1 = l.page("a").elements.get(0);
        eq(KeyNames.code("CTRL"), a1.keys[0], "ctrl first");
        eq(KeyNames.code("W"), a1.keys[1], "then W");
        eq("judgement.png", a1.icon, "icon");
        eq("Ctrl+W", LayoutDocument.describeKeys(d.bindingKeys("a1")), "description");
        d.setBindingKeys("a1", new ArrayList<>());
        check(d.element("a1").get("binding") == null, "binding removed");
        check(!d.parse().page("a").elements.get(0).hasBinding(), "unbound");
        d.setString("a1", "icon", null);
        check(!d.element("a1").containsKey("icon"), "icon removed");
        d.setJoystickKey("stick", "up", "UP");
        eq(KeyNames.code("UP"), d.parse().shared.get(2).keyUp, "joystick rebind");
        // Ctrl+Alt+Shift is reserved: the parser must refuse it.
        d.setBindingKeys("a1", Arrays.asList("CTRL", "ALT", "SHIFT", "Q"));
        try { d.parse(); throw new AssertionError("reserved combo accepted"); }
        catch (LayoutException e) { check(e.getMessage().contains("reserved"), e.getMessage()); }
    }

    static void pinchZoom() throws Exception {
        Layout l = parse(MINI_HEAD + "\"pages\":[{\"id\":\"p\",\"elements\":[{\"id\":\"pad\",\"type\":\"trackpad\","
                + "\"x\":0.0,\"y\":0.0,\"w\":1.0,\"h\":1.0}]}]}");
        final int[] wheel = {0};
        Sink s = new Sink() { @Override public void scroll(int n) { wheel[0] += n; } };
        ControllerEngine e = engine(l, s);           // 1000x500 px, slop 10 -> 20 px per notch
        e.pointerDown(1, 400, 250, 0);
        e.pointerMove(1, 450, 250);                  // a drag: right mouse held
        check(s.down.getOrDefault("M:2", false), "drag holds right mouse");
        e.pointerDown(2, 550, 250, 10);              // second finger: pinch, camera released
        check(!s.down.getOrDefault("M:2", false), "pinch releases right mouse");
        e.pointerMove(2, 610, 250);                  // spread 60 px -> 3 notches up
        eq(3, wheel[0], "spread = wheel up");
        e.pointerMove(1, 470, 250);                  // pinch back 20 px -> 1 down
        eq(2, wheel[0], "pinch = wheel down");
        e.pointerUp(2, 100);
        e.pointerMove(1, 300, 300);                  // leftover finger does nothing
        eq(0, s.moveX, "no mouse move after pinch");
        e.pointerUp(1, 120);
        check(s.balanced(), "balanced: " + s.log);
        // Reversed and disabled.
        Layout r = parse(MINI_HEAD + "\"pages\":[{\"id\":\"p\",\"elements\":[{\"id\":\"pad\",\"type\":\"trackpad\",\"reversePinch\":true,"
                + "\"x\":0.0,\"y\":0.0,\"w\":1.0,\"h\":1.0}]}]}");
        wheel[0] = 0;
        ControllerEngine e2 = engine(r, s);
        e2.pointerDown(1, 400, 250, 0); e2.pointerDown(2, 500, 250, 0); e2.pointerMove(2, 540, 250);
        eq(-2, wheel[0], "reversed");
        e2.releaseAll();
        Layout off = parse(MINI_HEAD + "\"pages\":[{\"id\":\"p\",\"elements\":[{\"id\":\"pad\",\"type\":\"trackpad\",\"pinchZoom\":false,"
                + "\"x\":0.0,\"y\":0.0,\"w\":1.0,\"h\":1.0}]}]}");
        wheel[0] = 0;
        ControllerEngine e3 = engine(off, s);
        e3.pointerDown(1, 400, 250, 0); e3.pointerDown(2, 500, 250, 0); e3.pointerMove(2, 600, 250);
        eq(0, wheel[0], "disabled");
        e3.releaseAll();
    }

    static void classTemplates() throws Exception {
        java.io.File[] files = Paths.get(layoutsDir, "classes").toFile().listFiles((d, n) -> n.endsWith(".layout.json"));
        check(files != null && files.length >= 9, "nine class templates");
        for (java.io.File f : files) {
            Layout l = LayoutParser.parse(TestJson.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
            eq(2, l.pages.size(), f.getName() + " pages");
            for (Layout.Page p : l.pages) {
                eq(12, p.elements.size(), f.getName() + " buttons on " + p.id);
                for (Layout.Element e : p.elements) check(e.hasBinding() && !e.label.isEmpty(), f.getName() + " " + e.id);
            }
        }
    }

    static void replaceLayout() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        Object other = read("classes/mage.layout.json");
        d.replaceWith(other);
        eq("Mage starter", d.tree().get("name"), "replaced");
        check(d.parse().page("utility") != null, "mage pages");
        check(d.undo(), "undo available");
        check(d.parse().page("a") != null, "original back");
    }

    static void chatAction() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        d.setBindingKeys("a1", Arrays.asList("ENTER"));
        d.setBindingAction("a1", "keyboard");
        eq("keyboard", d.bindingAction("a1"), "action stored");
        check(d.bindingKeys("a1").isEmpty(), "action replaces keys");
        Layout l = d.parse();
        Layout.Element a1 = l.page("a").elements.get(0);
        eq("keyboard", a1.action, "parsed action");
        check(a1.hasBinding(), "action counts as bound");
        // Pressing it sends nothing to the PC; it only asks for the chat box.
        final List<String> actions = new ArrayList<>();
        Sink s = new Sink() { @Override public void action(String name) { actions.add(name); } };
        ControllerEngine e = new ControllerEngine(l, s);
        e.setViewport(200, 100);
        float[] r = e.rect(a1);
        e.pointerDown(1, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2, 0);
        e.pointerUp(1, 50);
        eq(1, actions.size(), "one action");
        check(s.log.isEmpty(), "no input sent: " + s.log);
        // Choosing a key again removes the action; keys plus action is refused.
        d.setBindingKeys("a1", Arrays.asList("B"));
        check(d.bindingAction("a1") == null, "keys replace action");
        d.element("a1").put("binding", TestJson.parse("{\"action\":\"keyboard\",\"keys\":[\"B\"]}"));
        try { d.parse(); throw new AssertionError("keys + action accepted"); }
        catch (LayoutException ex) { check(ex.getMessage().contains("action"), ex.getMessage()); }
        d.setBindingAction("a1", null);
        check(d.bindingAction("a1") == null, "action cleared");
        eq("B", String.join(",", d.bindingKeys("a1")), "keys kept when clearing action");
    }

    static void editUndo() throws Exception {
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        check(!d.canUndo(), "nothing to undo");
        d.checkpoint();
        d.setRect("a1", 0.6, 0.6, 0.2, 0.2);
        d.checkpoint();
        d.delete("b1");
        check(d.undo(), "undo delete");
        check(d.element("b1") != null, "b1 back");
        eq(0.6, d.rect("a1")[0], "move kept");
        check(d.undo(), "undo move");
        eq(0.3, d.rect("a1")[0], "move undone");
        check(!d.undo(), "stack empty");
    }

    static void editRoundTrip() throws Exception {
        for (String f : new String[]{"paladin.layout.json", "blank.layout.json"}) {
            LayoutDocument d = new LayoutDocument(read(f));
            String json = JsonWriter.write(d.tree());
            Object back = TestJson.parse(json);
            Layout a = d.parse(), b = LayoutParser.parse(back);
            eq(a.pages.size(), b.pages.size(), f + " pages");
            eq(a.shared.size(), b.shared.size(), f + " shared");
            eq(JsonWriter.write(back), json, f + " stable output");
        }
        // Escapes and non-ASCII survive.
        LayoutDocument d = new LayoutDocument(TestJson.parse(mini("")));
        d.setString("a1", "label", "I \u00b7 \"Rot\"\\n");
        Object back = TestJson.parse(JsonWriter.write(d.tree()));
        LayoutDocument d2 = new LayoutDocument(back);
        eq(d.str("a1", "label"), d2.str("a1", "label"), "label round trip");
    }

    static void editEngineHelpers() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        eq("a", e.currentPage(), "starts on first page");
        Layout.Element hit = e.elementAt(350, 50);
        eq("a1", hit.id, "page element hit");
        e.setPage("b");
        eq("b1", e.elementAt(350, 50).id, "other page after setPage");
        e.setPage("zzz");
        eq("b", e.currentPage(), "unknown page ignored");
        check(e.elementAt(450, 50) == null, "empty spot");
        double[] c = e.toCanvas(100, 50);
        check(Math.abs(c[0] - 0.1) < 1e-6 && Math.abs(c[1] - 0.1) < 1e-6, "pixel to canvas " + Arrays.toString(c));
        check(s.log.isEmpty(), "no input sent: " + s.log);
    }

    // ---- parser -----------------------------------------------------------------------------

    static void templatePaladin() throws Exception {
        Layout l = LayoutParser.parse(read("paladin.layout.json"));
        eq(3, l.pages.size(), "pages");
        for (Layout.Page p : l.pages) eq(12, p.elements.size(), "abilities on " + p.id);
        eq(13, l.shared.size(), "shared elements");
        Layout.Element prot1 = l.page("prot").elements.get(0);
        eq(KeyNames.code("CTRL"), prot1.keys[0], "prot modifier");
        eq(KeyNames.code("1"), prot1.keys[1], "prot key");
        eq("auto", l.settings.areaMode, "area mode");
    }

    static void templateBlank() throws Exception {
        Layout l = LayoutParser.parse(read("blank.layout.json"));
        eq(1, l.pages.size(), "pages");
        eq(0, l.pages.get(0).elements.size(), "elements");
    }

    static void modifierOrder() throws Exception {
        Layout l = parse(mini(",{\"id\":\"x\",\"type\":\"button\",\"binding\":{\"keys\":[\"1\",\"SHIFT\"]},\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.1}"));
        Layout.Element x = null;
        for (Layout.Element e : l.shared) if (e.id.equals("x")) x = e;
        eq(KeyNames.code("SHIFT"), x.keys[0], "first key");
        eq(KeyNames.code("1"), x.keys[1], "second key");
    }

    static void badVersion() {
        try { parse("{\"schemaVersion\":2,\"id\":\"t\",\"pages\":[]}"); throw new AssertionError("accepted"); }
        catch (LayoutException e) { check(e.getMessage().contains("schemaVersion"), e.getMessage()); }
    }

    static void manyProblems() {
        String bad = MINI_HEAD + "\"theme\":{\"colors\":{\"knob\":\"blue\"}},\"pages\":[{\"id\":\"p\",\"elements\":["
                + "{\"id\":\"dup\",\"type\":\"button\",\"binding\":{\"keys\":[\"NOPE\"]},\"x\":0.95,\"y\":0,\"w\":0.1,\"h\":0.1},"
                + "{\"id\":\"dup\",\"type\":\"laser\",\"x\":0,\"y\":0,\"w\":0.1,\"h\":0.1}]}]}";
        try { parse(bad); throw new AssertionError("accepted"); }
        catch (LayoutException e) {
            String all = String.join("\n", e.problems);
            check(all.contains("unknown key 'NOPE'"), all);
            check(all.contains("past the canvas edge"), all);
            check(all.contains("duplicate element id"), all);
            check(all.contains("unknown type 'laser'"), all);
            check(all.contains("colours must be"), all);
        }
    }

    static void reservedCombo() {
        try {
            parse(mini(",{\"id\":\"q\",\"type\":\"button\",\"binding\":{\"keys\":[\"CTRL\",\"ALT\",\"SHIFT\",\"Q\"]},\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.1}"));
            throw new AssertionError("accepted");
        } catch (LayoutException e) { check(e.getMessage().contains("reserved"), e.getMessage()); }
    }

    static void unknownTarget() {
        try {
            parse(mini(",{\"id\":\"t3\",\"type\":\"page_switch\",\"target\":\"zzz\",\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.1}"));
            throw new AssertionError("accepted");
        } catch (LayoutException e) { check(e.getMessage().contains("unknown page 'zzz'"), e.getMessage()); }
    }

    static void iconNames() throws Exception {
        String ok = ",{\"id\":\"i\",\"type\":\"button\",\"icon\":\"bar-1.png\",\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.1}";
        Layout l = parse(mini(ok));
        eq("bar-1.png", l.shared.get(l.shared.size() - 1).icon, "valid icon kept");
        for (String bad : new String[]{"../x.png", "a/b.png", "x.exe", ".hidden.png", "C:\\\\x.png"}) {
            try {
                parse(mini(ok.replace("bar-1.png", bad)));
                throw new AssertionError("accepted " + bad);
            } catch (LayoutException e) { check(e.getMessage().contains("icon"), e.getMessage()); }
        }
    }

    // ---- engine -----------------------------------------------------------------------------

    static void viewport() throws Exception {
        Layout l = LayoutParser.parse(read("paladin.layout.json")); // aspect 1.8
        ControllerEngine e = new ControllerEngine(l, new Sink());
        e.setViewport(1000, 1000);
        Layout.Element stick = null;
        for (Layout.Element x : l.shared) if (x.type == Layout.Type.JOYSTICK) stick = x;
        float[] r = e.rect(stick);
        check(Math.abs((r[2] - r[0]) - (r[3] - r[1])) < 1.0f, "joystick should be square: " + (r[2] - r[0]) + "x" + (r[3] - r[1]));
        check(Math.abs(e.canvasHeight() - 1000 / 1.8f) < 0.5f, "canvas height " + e.canvasHeight());
    }

    static void tapButton() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        eq(ControllerEngine.HIT_PRESS, e.pointerDown(0, 350, 50, 0), "hit");
        e.pointerUp(0, 50);
        eq("[+1, -1]", s.log.toString(), "events");
    }

    static void comboOrder() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 150, 50, 0); e.pointerUp(0, 10); // tab b
        eq("b", e.currentPage(), "page");
        e.pointerDown(1, 350, 50, 20); e.pointerUp(1, 60);
        eq("[+CTRL, +1, -1, -CTRL]", s.log.toString(), "events");
    }

    static void refCount() throws Exception {
        String extra = ",{\"id\":\"s1\",\"type\":\"button\",\"binding\":{\"keys\":[\"SHIFT\"]},\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.2}"
                + ",{\"id\":\"s2\",\"type\":\"button\",\"binding\":{\"keys\":[\"SHIFT\",\"2\"]},\"x\":0.6,\"y\":0,\"w\":0.1,\"h\":0.2}";
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini(extra)), s);
        e.pointerDown(0, 550, 50, 0);
        e.pointerDown(1, 650, 50, 5);
        e.pointerUp(0, 10);
        eq("[+SHIFT, +2]", s.log.toString(), "shift still held");
        e.pointerUp(1, 20);
        eq("[+SHIFT, +2, -2, -SHIFT]", s.log.toString(), "events");
    }

    static void pageChangeWhileHeld() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 350, 50, 0);           // hold "1" on page a
        e.pointerDown(1, 150, 50, 5);           // switch to page b
        e.pointerUp(1, 10);
        e.pointerUp(0, 20);
        eq("[+1, -1]", s.log.toString(), "released original binding");
        check(s.balanced(), "balanced");
    }

    // Joystick: rect x 0..250, y 250..500 -> centre (125, 375), radius 125.
    static void joystick8() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 125, 375, 0);          // centre: nothing
        eq("[]", s.log.toString(), "centre");
        e.pointerMove(0, 125, 275);             // up
        e.pointerMove(0, 200, 300);             // up-right
        e.pointerMove(0, 225, 375);             // right
        e.pointerUp(0, 100);
        eq("[+W, +D, -W, -D]", s.log.toString(), "events");
    }

    static void joystick4() throws Exception {
        Sink s = new Sink();
        String json = mini("").replace("\"deadzone\":0.2,", "\"deadzone\":0.2,\"directions\":4,");
        ControllerEngine e = engine(parse(json), s);
        e.pointerDown(0, 125, 375, 0);
        e.pointerMove(0, 200, 300);             // exact diagonal rounds to one key only
        e.pointerUp(0, 10);
        eq(2, s.log.size(), "one key down and up: " + s.log);
    }

    static void joystickDeadzone() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 125, 375, 0);
        e.pointerMove(0, 145, 375);             // 0.16 of radius < 0.2 deadzone
        eq("[]", s.log.toString(), "inside deadzone");
        e.pointerMove(0, 160, 375);             // 0.28 of radius
        eq("[+D]", s.log.toString(), "outside deadzone");
        e.pointerUp(0, 10);
    }

    // Trackpad: rect x 500..1000, y 250..500.
    static void trackpadDrag() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 700, 400, 0);
        e.pointerMove(0, 705, 400);             // under slop
        eq("[]", s.log.toString(), "no press under slop");
        e.pointerMove(0, 720, 400);             // starts drag (no movement sent yet)
        eq("[+2]", s.log.toString(), "right button down");
        e.pointerMove(0, 730, 395);             // +10, -5 at sensitivity 2
        eq(20, s.moveX, "dx"); eq(-10, s.moveY, "dy");
        e.pointerUp(0, 500);
        eq("[+2, -2]", s.log.toString(), "events");
    }

    static void trackpadTap() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 700, 400, 0);
        e.pointerUp(0, 100);
        eq("[+1, -1]", s.log.toString(), "left click on tap");
        e.pointerDown(0, 700, 400, 200);
        e.pointerUp(0, 900);                    // too slow: no click
        eq(2, s.log.size(), "slow tap ignored");
        e.pointerDown(0, 700, 400, 1000);
        e.releaseAll();                         // focus lost mid-touch: must not click
        eq(2, s.log.size(), "releaseAll does not click");
    }

    static void toggle() throws Exception {
        String extra = ",{\"id\":\"tg\",\"type\":\"button\",\"behavior\":\"toggle\",\"binding\":{\"keys\":[\"SHIFT\"]},\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.2}";
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini(extra)), s);
        e.pointerDown(0, 550, 50, 0); e.pointerUp(0, 10);
        eq("[+SHIFT]", s.log.toString(), "latched");
        e.pointerDown(0, 550, 50, 20); e.pointerUp(0, 30);
        eq("[+SHIFT, -SHIFT]", s.log.toString(), "unlatched");
    }

    static void releaseAll() throws Exception {
        String extra = ",{\"id\":\"tg\",\"type\":\"button\",\"behavior\":\"toggle\",\"binding\":{\"keys\":[\"SHIFT\"]},\"x\":0.5,\"y\":0,\"w\":0.1,\"h\":0.2}";
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini(extra)), s);
        e.pointerDown(0, 550, 50, 0); e.pointerUp(0, 10);   // latch shift
        e.pointerDown(1, 350, 50, 0);                        // hold 1
        e.pointerDown(2, 125, 275, 0);                       // hold W
        e.pointerDown(3, 700, 400, 0); e.pointerMove(3, 760, 400); // drag right mouse
        check(e.anythingHeld(), "held before");
        e.releaseAll();
        check(!e.anythingHeld(), "nothing held after");
        check(s.balanced(), "host side balanced: " + s.log);
    }

    static void joystickSingleFinger() throws Exception {
        Sink s = new Sink();
        ControllerEngine e = engine(parse(mini("")), s);
        e.pointerDown(0, 125, 275, 0);
        eq(ControllerEngine.HIT_NONE, e.pointerDown(1, 125, 475, 5), "second finger ignored");
        e.pointerUp(1, 10);
        e.pointerUp(0, 20);
        eq("[+W, -W]", s.log.toString(), "events");
    }

    static void fuzz() throws Exception {
        Layout l = LayoutParser.parse(read("paladin.layout.json"));
        Random rnd = new Random(42);
        for (int round = 0; round < 300; round++) {
            Sink s = new Sink(); // throws on any double press / release without press
            ControllerEngine e = new ControllerEngine(l, s);
            e.setViewport(1800, 1000);
            List<Integer> active = new ArrayList<>();
            long t = 0;
            for (int step = 0; step < 200; step++) {
                t += rnd.nextInt(80);
                int op = rnd.nextInt(10);
                if (op < 3 && active.size() < 5) {
                    int id = rnd.nextInt(8);
                    if (!active.contains(id)) active.add(id);
                    e.pointerDown(id, rnd.nextFloat() * 1800, rnd.nextFloat() * 1000, t);
                } else if (op < 7 && !active.isEmpty()) {
                    e.pointerMove(active.get(rnd.nextInt(active.size())), rnd.nextFloat() * 1800, rnd.nextFloat() * 1000);
                } else if (op < 9 && !active.isEmpty()) {
                    e.pointerUp(active.remove(rnd.nextInt(active.size())), t);
                } else if (rnd.nextInt(10) == 0) {
                    e.releaseAll(); active.clear();
                }
            }
            for (int id : active) e.pointerUp(id, t);
            // Only latched toggles may remain (none in this template), so all should be up.
            check(s.balanced(), "round " + round + " left input held: " + s.down);
            check(!e.anythingHeld(), "engine thinks something is held");
        }
    }
}
