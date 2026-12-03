package com.neuromix.dj;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Una accion programada. Es una INTENCION, no una orden de bajo nivel:
 * el motor decide como resolverla en sample/beat.
 *
 * Todo se ancla a (trackId, bar). Nunca a segundos de reloj.
 */
public final class Cue {

    public enum Type { TRANSITION, FX, DROP, NOTE }

    public final String id;
    public final String trackId;
    public final int bar;
    public final Type type;
    public final Map<String, Object> params;
    public final String why;

    public Cue(String id, String trackId, int bar, Type type,
               Map<String, Object> params, String why) {
        this.id = id;
        this.trackId = trackId;
        this.bar = bar;
        this.type = type;
        this.params = Collections.unmodifiableMap(new LinkedHashMap<String, Object>(params));
        this.why = why == null ? "" : why;
    }

    public static Cue transition(String id, String trackId, int bar,
                                 String to, String style, int bars, String why) {
        Map<String, Object> p = new LinkedHashMap<String, Object>();
        p.put("to", to);
        p.put("style", style);
        p.put("bars", Integer.valueOf(bars));
        return new Cue(id, trackId, bar, Type.TRANSITION, p, why);
    }

    public static Cue fx(String id, String trackId, int bar,
                         String fx, double amount, int bars, String why) {
        Map<String, Object> p = new LinkedHashMap<String, Object>();
        p.put("fx", fx);
        p.put("amount", Double.valueOf(amount));
        p.put("bars", Integer.valueOf(bars));
        return new Cue(id, trackId, bar, Type.FX, p, why);
    }

    public static Cue drop(String id, String trackId, int bar, String why) {
        return new Cue(id, trackId, bar, Type.DROP, new LinkedHashMap<String, Object>(), why);
    }

    public static Cue note(String id, String trackId, int bar, String why) {
        return new Cue(id, trackId, bar, Type.NOTE, new LinkedHashMap<String, Object>(), why);
    }

    public String param(String key) {
        Object value = params.get(key);
        return value == null ? null : String.valueOf(value);
    }

    public int intParam(String key, int fallback) {
        Object value = params.get(key);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    public double doubleParam(String key, double fallback) {
        Object value = params.get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : fallback;
    }

    public String describe() {
        StringBuilder sb = new StringBuilder();
        sb.append(type).append(" bar ").append(bar);
        if (type == Type.TRANSITION) {
            sb.append(" -> ").append(param("to"))
              .append(" [").append(param("style"))
              .append(", ").append(intParam("bars", 8)).append(" bars]");
        } else if (type == Type.FX) {
            sb.append(" ").append(param("fx")).append(" ")
              .append(doubleParam("amount", 0.5)).append(" x ")
              .append(intParam("bars", 4)).append(" bars");
        }
        if (!why.isEmpty()) sb.append(" -- ").append(why);
        return sb.toString();
    }
}
