package com.neuromix.dj;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JSON minimo, sin dependencias. Es la frontera con el LLM: el modelo escribe
 * JSON, el motor lo parsea y lo valida. Nada de eval, nada de reflexion.
 *
 * Java 8 / Android compatible: sin records, sin var, sin java.time.
 */
public final class Json {

    public static final class ParseException extends RuntimeException {
        public ParseException(String message) {
            super(message);
        }
    }

    private final String src;
    private int i;

    private Json(String src) {
        this.src = src;
    }

    public static Object parse(String text) {
        if (text == null) throw new ParseException("json nulo");
        Json p = new Json(text);
        p.ws();
        Object value = p.value();
        p.ws();
        if (p.i < p.src.length()) throw p.err("texto sobrante en la posicion " + p.i);
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object value = parse(text);
        if (!(value instanceof Map)) throw new ParseException("se esperaba un objeto JSON");
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> parseArray(String text) {
        Object value = parse(text);
        if (!(value instanceof List)) throw new ParseException("se esperaba un array JSON");
        return (List<Object>) value;
    }

    // ---------------------------------------------------------------- parse

    private Object value() {
        if (i >= src.length()) throw err("fin inesperado");
        char c = src.charAt(i);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return string();
            case 't': literal("true"); return Boolean.TRUE;
            case 'f': literal("false"); return Boolean.FALSE;
            case 'n': literal("null"); return null;
            default:
                if (c == '-' || (c >= '0' && c <= '9')) return number();
                throw err("caracter inesperado '" + c + "'");
        }
    }

    private Map<String, Object> object() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        i++; // {
        ws();
        if (peek() == '}') { i++; return map; }
        while (true) {
            ws();
            if (peek() != '"') throw err("se esperaba clave entre comillas");
            String key = string();
            ws();
            expect(':');
            ws();
            map.put(key, value());
            ws();
            char c = peek();
            if (c == ',') { i++; continue; }
            if (c == '}') { i++; return map; }
            throw err("se esperaba ',' o '}'");
        }
    }

    private List<Object> array() {
        List<Object> list = new ArrayList<Object>();
        i++; // [
        ws();
        if (peek() == ']') { i++; return list; }
        while (true) {
            ws();
            list.add(value());
            ws();
            char c = peek();
            if (c == ',') { i++; continue; }
            if (c == ']') { i++; return list; }
            throw err("se esperaba ',' o ']'");
        }
    }

    private String string() {
        expect('"');
        StringBuilder sb = new StringBuilder();
        while (i < src.length()) {
            char c = src.charAt(i++);
            if (c == '"') return sb.toString();
            if (c != '\\') { sb.append(c); continue; }
            if (i >= src.length()) throw err("escape incompleto");
            char e = src.charAt(i++);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    if (i + 4 > src.length()) throw err("\\u incompleto");
                    String hex = src.substring(i, i + 4);
                    try {
                        sb.append((char) Integer.parseInt(hex, 16));
                    } catch (NumberFormatException ex) {
                        throw err("\\u invalido: " + hex);
                    }
                    i += 4;
                    break;
                default: throw err("escape invalido '\\" + e + "'");
            }
        }
        throw err("cadena sin cerrar");
    }

    private Double number() {
        int start = i;
        if (peek() == '-') i++;
        while (i < src.length() && Character.isDigit(src.charAt(i))) i++;
        if (i < src.length() && src.charAt(i) == '.') {
            i++;
            while (i < src.length() && Character.isDigit(src.charAt(i))) i++;
        }
        if (i < src.length() && (src.charAt(i) == 'e' || src.charAt(i) == 'E')) {
            i++;
            if (i < src.length() && (src.charAt(i) == '+' || src.charAt(i) == '-')) i++;
            while (i < src.length() && Character.isDigit(src.charAt(i))) i++;
        }
        String raw = src.substring(start, i);
        try {
            return Double.valueOf(raw);
        } catch (NumberFormatException e) {
            throw err("numero invalido '" + raw + "'");
        }
    }

    private void literal(String word) {
        if (!src.startsWith(word, i)) throw err("se esperaba " + word);
        i += word.length();
    }

    private void ws() {
        while (i < src.length()) {
            char c = src.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++;
            else break;
        }
    }

    private char peek() {
        return i < src.length() ? src.charAt(i) : '\0';
    }

    private void expect(char c) {
        if (peek() != c) throw err("se esperaba '" + c + "'");
        i++;
    }

    private ParseException err(String message) {
        int line = 1, col = 1;
        for (int k = 0; k < i && k < src.length(); k++) {
            if (src.charAt(k) == '\n') { line++; col = 1; } else col++;
        }
        return new ParseException(message + " (linea " + line + ", columna " + col + ")");
    }

    // ---------------------------------------------------------------- write

    public static String write(Object value) {
        StringBuilder sb = new StringBuilder();
        write(value, sb);
        return sb.toString();
    }

    public static String pretty(Object value) {
        StringBuilder sb = new StringBuilder();
        pretty(value, sb, 0);
        return sb.toString();
    }

    private static void write(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            quote((String) value, sb);
        } else if (value instanceof Boolean) {
            sb.append(value.toString());
        } else if (value instanceof Number) {
            number((Number) value, sb);
        } else if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                quote(String.valueOf(e.getKey()), sb);
                sb.append(':');
                write(e.getValue(), sb);
            }
            sb.append('}');
        } else if (value instanceof Iterable) {
            sb.append('[');
            boolean first = true;
            for (Object item : (Iterable<?>) value) {
                if (!first) sb.append(',');
                first = false;
                write(item, sb);
            }
            sb.append(']');
        } else if (value instanceof Object[]) {
            sb.append('[');
            Object[] arr = (Object[]) value;
            for (int k = 0; k < arr.length; k++) {
                if (k > 0) sb.append(',');
                write(arr[k], sb);
            }
            sb.append(']');
        } else {
            quote(value.toString(), sb);
        }
    }

    private static void number(Number n, StringBuilder sb) {
        double d = n.doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            sb.append("0");
        } else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
            sb.append((long) d);
        } else {
            sb.append(String.format(Locale.ROOT, "%s", d));
        }
    }

    private static void quote(String s, StringBuilder sb) {
        sb.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }

    private static void pretty(Object value, StringBuilder sb, int depth) {
        String pad = indent(depth);
        String pad2 = indent(depth + 1);
        if (value instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) value;
            if (map.isEmpty()) { sb.append("{}"); return; }
            sb.append("{\n");
            int k = 0;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                sb.append(pad2);
                quote(String.valueOf(e.getKey()), sb);
                sb.append(": ");
                pretty(e.getValue(), sb, depth + 1);
                if (++k < map.size()) sb.append(',');
                sb.append('\n');
            }
            sb.append(pad).append('}');
        } else if (value instanceof Iterable) {
            List<Object> items = new ArrayList<Object>();
            for (Object item : (Iterable<?>) value) items.add(item);
            if (items.isEmpty()) { sb.append("[]"); return; }
            sb.append("[\n");
            for (int k = 0; k < items.size(); k++) {
                sb.append(pad2);
                pretty(items.get(k), sb, depth + 1);
                if (k < items.size() - 1) sb.append(',');
                sb.append('\n');
            }
            sb.append(pad).append(']');
        } else {
            write(value, sb);
        }
    }

    private static String indent(int depth) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < depth; k++) sb.append("  ");
        return sb.toString();
    }

    // -------------------------------------------------------------- helpers

    public static String str(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? null : String.valueOf(value);
    }

    public static String reqStr(Map<String, Object> map, String key, String where) {
        String value = str(map, key);
        if (value == null || value.trim().isEmpty()) {
            throw new ParseException(where + ": falta \"" + key + "\"");
        }
        return value.trim();
    }

    public static int intOr(Map<String, Object> map, String key, int fallback) {
        Object value = map.get(key);
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try { return (int) Double.parseDouble(((String) value).trim()); }
            catch (NumberFormatException ignored) { return fallback; }
        }
        return fallback;
    }

    public static int reqInt(Map<String, Object> map, String key, String where) {
        Object value = map.get(key);
        if (value == null) throw new ParseException(where + ": falta \"" + key + "\"");
        int parsed = intOr(map, key, Integer.MIN_VALUE);
        if (parsed == Integer.MIN_VALUE) {
            throw new ParseException(where + ": \"" + key + "\" no es un numero");
        }
        return parsed;
    }

    public static double doubleOr(Map<String, Object> map, String key, double fallback) {
        Object value = map.get(key);
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try { return Double.parseDouble(((String) value).trim()); }
            catch (NumberFormatException ignored) { return fallback; }
        }
        return fallback;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> reqList(Map<String, Object> map, String key, String where) {
        Object value = map.get(key);
        if (!(value instanceof List)) throw new ParseException(where + ": \"" + key + "\" debe ser un array");
        return (List<Object>) value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object value, String where) {
        if (!(value instanceof Map)) throw new ParseException(where + " debe ser un objeto");
        return (Map<String, Object>) value;
    }
}
