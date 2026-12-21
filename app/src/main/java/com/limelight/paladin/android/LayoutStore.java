package com.limelight.paladin.android;

import android.content.Context;
import android.util.Log;

import com.limelight.paladin.core.Layout;
import com.limelight.paladin.core.LayoutException;
import com.limelight.paladin.core.LayoutParser;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Finds the layout to use. Order:
 * 1. {app external files}/paladin/active.layout.json  (copy one there with adb push, see README)
 * 2. the bundled asset paladin/default.layout.json
 *
 * The layout is re-read every time the controller is shown, so editing the file and
 * toggling the controller off and on applies changes without rebuilding the app.
 */
public final class LayoutStore {
    static final String TAG = "PaladinFold";
    static final String ASSET = "paladin/default.layout.json";
    static final String USER_DIR = "paladin";
    static final String USER_FILE = "active.layout.json";
    private static final int MAX_BYTES = 1024 * 1024;

    public static final class Result {
        public final Layout layout;
        /** Where the layout came from, for logs and messages. */
        public final String source;
        /** Non-null when the user file was rejected and the default was used instead. */
        public final String warning;

        Result(Layout layout, String source, String warning) {
            this.layout = layout; this.source = source; this.warning = warning;
        }
    }

    private LayoutStore() {}

    /** Path users copy their layout to (may be null if external storage is unavailable). */
    public static File userFile(Context ctx) {
        File base = ctx.getExternalFilesDir(null);
        return base == null ? null : new File(new File(base, USER_DIR), USER_FILE);
    }

    public static Result load(Context ctx) {
        String warning = null;
        File user = userFile(ctx);
        if (user != null && user.isFile()) {
            try {
                Layout l = parse(readAll(new FileInputStream(user)));
                Log.i(TAG, "Loaded layout '" + l.name + "' from " + user);
                return new Result(l, user.getPath(), null);
            } catch (LayoutException e) {
                for (String p : e.problems) Log.w(TAG, "Layout problem: " + p);
                warning = "Layout file rejected: " + e.getMessage() + ". Using the default layout.";
            } catch (IOException | JSONException e) {
                Log.w(TAG, "Could not read " + user, e);
                warning = "Could not read layout file (" + e.getMessage() + "). Using the default layout.";
            }
        }
        try {
            Layout l = parse(readAll(ctx.getAssets().open(ASSET)));
            return new Result(l, "asset:" + ASSET, warning);
        } catch (IOException | JSONException | LayoutException e) {
            // The bundled default is validated by unit tests, so this means a broken build.
            throw new IllegalStateException("Bundled Paladin layout is invalid", e);
        }
    }

    /**
     * The tree of the layout currently in use, for the editor: the user file if it parses,
     * otherwise the bundled default (saving then creates the user file).
     */
    public static Object loadTree(Context ctx) throws IOException, JSONException {
        File user = userFile(ctx);
        if (user != null && user.isFile()) {
            try {
                Object tree = JsonTree.parse(stripBom(readAll(new FileInputStream(user))));
                LayoutParser.parse(tree);
                return tree;
            } catch (LayoutException | JSONException | IOException e) {
                Log.w(TAG, "Editor: user layout unusable, starting from the default", e);
            }
        }
        return JsonTree.parse(stripBom(readAll(ctx.getAssets().open(ASSET))));
    }

    private static final int KEEP_BACKUPS = 10;

    /**
     * Writes the layout atomically (temp file, then rename) after copying the previous file to
     * paladin/backups/. Keeps the newest KEEP_BACKUPS backups. Returns the saved file.
     */
    public static File save(Context ctx, String json) throws IOException {
        File user = userFile(ctx);
        if (user == null) throw new IOException("external storage is not available");
        File dir = user.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        if (user.isFile()) {
            File backups = new File(dir, "backups");
            if (backups.isDirectory() || backups.mkdirs()) {
                String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date());
                copyFile(user, new File(backups, "active-" + stamp + ".layout.json"));
                File[] old = backups.listFiles((d, n) -> n.startsWith("active-") && n.endsWith(".layout.json"));
                if (old != null && old.length > KEEP_BACKUPS) {
                    java.util.Arrays.sort(old, (a, b) -> a.getName().compareTo(b.getName()));
                    for (int i = 0; i < old.length - KEEP_BACKUPS; i++) {
                        if (!old[i].delete()) Log.w(TAG, "Could not delete old backup " + old[i]);
                    }
                }
            }
        }
        File tmp = new File(dir, USER_FILE + ".tmp");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if (!tmp.renameTo(user)) {
            // Some file systems refuse to rename over an existing file.
            if (!user.delete() || !tmp.renameTo(user)) throw new IOException("cannot replace " + user);
        }
        Log.i(TAG, "Saved layout to " + user);
        return user;
    }

    private static void copyFile(File from, File to) throws IOException {
        try (InputStream in = new FileInputStream(from); java.io.OutputStream out = new java.io.FileOutputStream(to)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    private static String stripBom(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    static Layout parse(String text) throws JSONException, LayoutException {
        if (text.startsWith("\uFEFF")) text = text.substring(1); // BOM from Windows editors
        return LayoutParser.parse(JsonTree.parse(text));
    }

    private static String readAll(InputStream in) throws IOException {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = is.read(buf)) > 0) {
                total += n;
                if (total > MAX_BYTES) throw new IOException("layout file is larger than 1 MB");
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
