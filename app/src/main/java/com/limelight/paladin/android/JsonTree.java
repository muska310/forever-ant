package com.limelight.paladin.android;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts JSON text into the plain Map/List tree that LayoutParser reads. */
final class JsonTree {
    private JsonTree() {}

    static Object parse(String text) throws JSONException {
        Object v = new JSONTokener(text).nextValue();
        return convert(v);
    }

    private static Object convert(Object v) throws JSONException {
        if (v == null || v == JSONObject.NULL) return null;
        if (v instanceof JSONObject) {
            JSONObject o = (JSONObject) v;
            Map<String, Object> m = new LinkedHashMap<>();
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                m.put(k, convert(o.get(k)));
            }
            return m;
        }
        if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v;
            List<Object> l = new ArrayList<>(a.length());
            for (int i = 0; i < a.length(); i++) l.add(convert(a.get(i)));
            return l;
        }
        return v; // String, Boolean, Integer, Long, Double
    }
}
