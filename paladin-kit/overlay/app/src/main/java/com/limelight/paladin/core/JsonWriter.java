package com.limelight.paladin.core;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Writes a Map/List tree (as read by LayoutParser) back to JSON text. Small objects and
 * arrays (such as one element) stay on one line so a saved layout is still easy to edit by
 * hand; larger ones are indented. Non-ASCII text is kept as is (write the result as UTF-8).
 */
public final class JsonWriter {
    private static final int INLINE_MAX = 240;

    private JsonWriter() {}

    public static String write(Object tree) {
        StringBuilder sb = new StringBuilder();
        pretty(sb, tree, 0);
        sb.append('\n');
        return sb.toString();
    }

    private static void pretty(StringBuilder sb, Object v, int indent) {
        String compact = compact(v);
        boolean container = v instanceof Map || v instanceof List;
        if (!container || compact.length() + indent <= INLINE_MAX && !hasLargeChild(v)) {
            sb.append(compact);
            return;
        }
        String pad = spaces(indent + 2);
        if (v instanceof Map) {
            @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) v;
            sb.append("{\n");
            Iterator<Map.Entry<String, Object>> it = m.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Object> e = it.next();
                sb.append(pad);
                string(sb, e.getKey());
                sb.append(": ");
                pretty(sb, e.getValue(), indent + 2);
                if (it.hasNext()) sb.append(',');
                sb.append('\n');
            }
            sb.append(spaces(indent)).append('}');
        } else {
            @SuppressWarnings("unchecked") List<Object> l = (List<Object>) v;
            sb.append("[\n");
            for (int i = 0; i < l.size(); i++) {
                sb.append(pad);
                pretty(sb, l.get(i), indent + 2);
                if (i < l.size() - 1) sb.append(',');
                sb.append('\n');
            }
            sb.append(spaces(indent)).append(']');
        }
    }

    /** Lists of objects (pages, elements) always get one entry per line. */
    private static boolean hasLargeChild(Object v) {
        if (v instanceof List) {
            List<?> l = (List<?>) v;
            return l.size() > 1 && l.get(0) instanceof Map;
        }
        if (v instanceof Map) {
            for (Object c : ((Map<?, ?>) v).values()) if (hasLargeChild(c)) return true;
        }
        return false;
    }

    private static String compact(Object v) {
        StringBuilder sb = new StringBuilder();
        compact(sb, v);
        return sb.toString();
    }

    private static void compact(StringBuilder sb, Object v) {
        if (v == null) { sb.append("null"); return; }
        if (v instanceof String) { string(sb, (String) v); return; }
        if (v instanceof Boolean) { sb.append(v); return; }
        if (v instanceof Number) { number(sb, (Number) v); return; }
        if (v instanceof Map) {
            @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) v;
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : m.entrySet()) {
                if (!first) sb.append(", ");
                first = false;
                string(sb, e.getKey());
                sb.append(": ");
                compact(sb, e.getValue());
            }
            sb.append('}');
            return;
        }
        if (v instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object o : (List<?>) v) {
                if (!first) sb.append(", ");
                first = false;
                compact(sb, o);
            }
            sb.append(']');
            return;
        }
        string(sb, v.toString());
    }

    private static void number(StringBuilder sb, Number n) {
        if (n instanceof Integer || n instanceof Long || n instanceof Short || n instanceof Byte) {
            sb.append(n.longValue());
            return;
        }
        double d = n.doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) { sb.append('0'); return; }
        String s = BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
        sb.append(s);
    }

    private static void string(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    private static String spaces(int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(' ');
        return sb.toString();
    }
}
