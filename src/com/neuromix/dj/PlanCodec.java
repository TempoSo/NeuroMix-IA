package com.neuromix.dj;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Traduce entre el JSON que produce el LLM y el modelo del motor.
 *
 * Es deliberadamente tolerante con alias (do/action/type, track/trackId, ...)
 * porque los modelos pequenos varian mucho, pero estricto con lo que importa:
 * ids, compases, tipos y parametros. Un error aqui se devuelve al agente con
 * texto util para que se corrija solo.
 */
public final class PlanCodec {

    public static final class Error extends RuntimeException {
        public Error(String message) {
            super(message);
        }
    }

    private PlanCodec() {
    }

    public static SetPlan decode(String json) {
        if (json == null || json.trim().isEmpty()) throw new Error("plan vacio");
        Map<String, Object> root;
        try {
            root = Json.parseObject(json);
        } catch (Json.ParseException e) {
            throw new Error("JSON invalido: " + e.getMessage());
        }

        int version = Json.intOr(root, "version", 0);
        String name = Json.str(root, "name");
        List<Object> raw;
        try {
            raw = Json.reqList(root, "cues", "plan");
        } catch (Json.ParseException e) {
            throw new Error(e.getMessage());
        }
        if (raw.isEmpty()) throw new Error("el plan no tiene cues");

        List<Cue> cues = new ArrayList<Cue>();
        int index = 0;
        for (Object item : raw) {
            index++;
            cues.add(decodeCue(item, index));
        }
        return new SetPlan(version, name, cues);
    }

    private static Cue decodeCue(Object item, int index) {
        String where = "cue #" + index;
        Map<String, Object> map;
        try {
            map = Json.asMap(item, where);
        } catch (Json.ParseException e) {
            throw new Error(e.getMessage());
        }

        String id = first(map, "id", "cueId", "cue");
        if (id == null) id = "c" + index;
        where = "cue " + id;

        String track = first(map, "track", "trackId", "from");
        if (track == null) throw new Error(where + ": falta \"track\"");

        int bar;
        try {
            bar = Json.reqInt(map, firstKey(map, "bar", "atBar", "at"), where);
        } catch (Json.ParseException e) {
            throw new Error(e.getMessage());
        }
        if (bar < 0) throw new Error(where + ": \"bar\" no puede ser negativo");

        String action = first(map, "do", "action", "type", "cmd");
        if (action == null) throw new Error(where + ": falta \"do\" (transition, fx, drop, note)");
        Cue.Type type = typeOf(action, where);

        Map<String, Object> params = new LinkedHashMap<String, Object>();
        String why = first(map, "why", "reason", "porque");

        if (type == Cue.Type.TRANSITION) {
            String to = first(map, "to", "target", "next", "into");
            if (to == null) throw new Error(where + ": transicion sin \"to\"");
            String style = first(map, "style", "transition", "mode");
            if (style == null) style = "EQ";
            style = style.toUpperCase(Locale.ROOT);
            int bars = Json.intOr(map, "bars", 8);
            params.put("to", to);
            params.put("style", style);
            params.put("bars", Integer.valueOf(bars));
        } else if (type == Cue.Type.FX) {
            String fx = first(map, "fx", "effect", "name");
            if (fx == null) throw new Error(where + ": FX sin \"fx\"");
            double amount = Json.doubleOr(map, firstKey(map, "amount", "value", "depth"), 0.5);
            int bars = Json.intOr(map, "bars", 4);
            params.put("fx", fx.toLowerCase(Locale.ROOT));
            params.put("amount", Double.valueOf(amount));
            params.put("bars", Integer.valueOf(bars));
        }
        return new Cue(id, track, bar, type, params, why);
    }

    private static Cue.Type typeOf(String raw, String where) {
        String v = raw.trim().toUpperCase(Locale.ROOT);
        if (v.equals("TRANSITION") || v.equals("TRANSICION") || v.equals("MIX")
                || v.equals("MEZCLA")) return Cue.Type.TRANSITION;
        if (v.equals("FX") || v.equals("EFFECT") || v.equals("EFECTO")
                || v.equals("FILTER")) return Cue.Type.FX;
        if (v.equals("DROP") || v.equals("BAJON")) return Cue.Type.DROP;
        if (v.equals("NOTE") || v.equals("NOTA") || v.equals("COMMENT")) return Cue.Type.NOTE;
        throw new Error(where + ": tipo desconocido \"" + raw
                + "\". Usa transition, fx, drop o note.");
    }

    private static String first(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            String value = Json.str(map, key);
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        return null;
    }

    private static String firstKey(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key)) return key;
        }
        return keys[0];
    }

    // ---------------------------------------------------------------- encode

    public static String encode(SetPlan plan) {
        return Json.pretty(toMap(plan));
    }

    public static String encodeCompact(SetPlan plan) {
        return Json.write(toMap(plan));
    }

    private static Map<String, Object> toMap(SetPlan plan) {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("version", Integer.valueOf(plan.version));
        if (plan.name != null && !plan.name.isEmpty()) root.put("name", plan.name);
        List<Object> cues = new ArrayList<Object>();
        for (Cue cue : plan.cues) {
            Map<String, Object> c = new LinkedHashMap<String, Object>();
            c.put("id", cue.id);
            c.put("track", cue.trackId);
            c.put("bar", Integer.valueOf(cue.bar));
            c.put("do", cue.type.name().toLowerCase(Locale.ROOT));
            if (cue.type == Cue.Type.TRANSITION) {
                c.put("to", cue.param("to"));
                c.put("style", cue.param("style"));
                c.put("bars", Integer.valueOf(cue.intParam("bars", 8)));
            } else if (cue.type == Cue.Type.FX) {
                c.put("fx", cue.param("fx"));
                c.put("amount", Double.valueOf(cue.doubleParam("amount", 0.5)));
                c.put("bars", Integer.valueOf(cue.intParam("bars", 4)));
            }
            if (!cue.why.isEmpty()) c.put("why", cue.why);
            cues.add(c);
        }
        root.put("cues", cues);
        return root;
    }
}
