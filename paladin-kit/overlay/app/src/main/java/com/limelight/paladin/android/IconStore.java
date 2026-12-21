package com.limelight.paladin.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads button icons from {app external files}/paladin/icons/. Icon names are validated by
 * LayoutParser (bare file names only), so this never reads outside that folder.
 *
 * Icons are the user's own files: none are bundled with the app. Bitmaps are downsampled to
 * at most MAX_PX on their longer side and cached for the lifetime of the controller view.
 */
final class IconStore {
    static final String DIR = "icons";
    private static final int MAX_PX = 256;

    private final File dir;
    private final Map<String, Bitmap> cache = new HashMap<>();

    IconStore(Context ctx) {
        File base = ctx.getExternalFilesDir(null);
        dir = base == null ? null : new File(new File(base, LayoutStore.USER_DIR), DIR);
    }

    /** @return the bitmap, or null if the file is missing or unreadable (logged once). */
    Bitmap get(String name) {
        if (name == null || dir == null) return null;
        if (cache.containsKey(name)) return cache.get(name);
        Bitmap bmp = null;
        File f = new File(dir, name);
        if (f.isFile()) {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), bounds);
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PX) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            bmp = BitmapFactory.decodeFile(f.getPath(), opts);
            if (bmp == null) Log.w(LayoutStore.TAG, "Unreadable icon: " + f);
        } else {
            Log.w(LayoutStore.TAG, "Icon not found: " + f);
        }
        cache.put(name, bmp); // cache misses too, so a missing file is not retried every frame
        return bmp;
    }

    /** Icon file names in the user's icon folder that a layout may reference, sorted. */
    static java.util.List<String> list(Context ctx) {
        java.util.List<String> out = new java.util.ArrayList<>();
        File base = ctx.getExternalFilesDir(null);
        if (base == null) return out;
        File[] files = new File(new File(base, LayoutStore.USER_DIR), DIR).listFiles();
        if (files == null) return out;
        for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.matches("[A-Za-z0-9_\\-][A-Za-z0-9_.\\-]{0,63}\\.(?i:png|jpe?g|webp)")) out.add(n);
        }
        java.util.Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    void clear() {
        for (Bitmap b : cache.values()) if (b != null) b.recycle();
        cache.clear();
    }
}
