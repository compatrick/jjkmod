package com.jjkmod.core.ability;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** One effect step of an ability: a type plus parameters, read from the ability sheet. */
public record Effect(String type, JsonObject params) {
    public static final Set<String> TYPES = Set.of("projectile", "beam", "area", "dash", "self", "target", "summon", "swap",
            "blocks", "explosion", "lightning", "state", "transform", "cleanse", "teleport", "reveal", "copy", "purple200", "domain");

    /** A status effect to apply: vanilla id, seconds and amplifier. */
    public record Status(String id, double seconds, int amp) {}

    public double num(String key, double def) {
        JsonElement e = params.get(key);
        return e == null ? def : e.getAsDouble();
    }

    public String str(String key, String def) {
        JsonElement e = params.get(key);
        return e == null ? def : e.getAsString();
    }

    public boolean bool(String key) {
        JsonElement e = params.get(key);
        return e != null && e.getAsBoolean();
    }

    public boolean has(String key) {
        return params.has(key);
    }

    public List<Status> statuses() {
        List<Status> out = new ArrayList<>();
        JsonArray arr = params.has("effects") ? params.getAsJsonArray("effects") : null;
        if (arr == null) return out;
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Status(o.get("id").getAsString(), o.get("seconds").getAsDouble(),
                    o.has("amp") ? o.get("amp").getAsInt() : 0));
        }
        return out;
    }
}
