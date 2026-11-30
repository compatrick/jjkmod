package com.jjkmod.core.technique;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Data-driven list of universal techniques. Also the God-of-Jujutsu completion checklist source (spec 12). */
public final class TechniqueRoster {
    public static final String DEFAULT_PATH = "/data/jjkmod/jujutsu/techniques.json";
    private static TechniqueRoster defaults;

    private final Map<String, Technique> byId = new LinkedHashMap<>();

    public TechniqueRoster(List<Technique> list) {
        for (Technique t : list) {
            if (byId.putIfAbsent(t.id(), t) != null) throw new IllegalArgumentException("Duplicate technique " + t.id());
            if (t.available() && t.gesture().isBlank()) {
                throw new IllegalArgumentException(t.id() + " is available but has no gesture");
            }
            if (t.costSurvival() < 0 || t.costHardcore() < 0 || t.cooldownSurvival() < 0 || t.cooldownHardcore() < 0) {
                throw new IllegalArgumentException(t.id() + ": negative cost/cooldown");
            }
        }
    }

    public static synchronized TechniqueRoster defaults() {
        if (defaults == null) defaults = load(DEFAULT_PATH);
        return defaults;
    }

    public static TechniqueRoster load(String path) {
        InputStream in = TechniqueRoster.class.getResourceAsStream(path);
        if (in == null) throw new IllegalStateException("Missing " + path);
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path, e);
        }
    }

    public static TechniqueRoster parse(JsonObject root) {
        List<Technique> list = new ArrayList<>();
        for (JsonElement e : root.getAsJsonArray("techniques")) {
            JsonObject o = e.getAsJsonObject();
            JsonObject cost = o.getAsJsonObject("cost"), cd = o.getAsJsonObject("cooldown"), dur = o.getAsJsonObject("duration");
            JsonObject tr = o.getAsJsonObject("training");
            list.add(new Technique(
                    o.get("id").getAsString(),
                    o.get("name").getAsString(),
                    o.get("gesture").getAsString(),
                    Technique.Status.valueOf(o.get("status").getAsString().toUpperCase(Locale.ROOT)),
                    cost.get("survival").getAsDouble(), cost.get("hardcore").getAsDouble(),
                    cd.get("survival").getAsDouble(), cd.get("hardcore").getAsDouble(),
                    dur.get("survival").getAsDouble(), dur.get("hardcore").getAsDouble(),
                    o.get("power").getAsDouble(),
                    o.get("description").getAsString(),
                    tr.get("practice").getAsInt(),
                    tr.get("objective").getAsString()));
        }
        return new TechniqueRoster(list);
    }

    public Optional<Technique> get(String id) { return Optional.ofNullable(id == null ? null : byId.get(id)); }
    public List<Technique> all() { return Collections.unmodifiableList(new ArrayList<>(byId.values())); }
    public List<Technique> available() { return byId.values().stream().filter(Technique::available).toList(); }

    public Optional<Technique> byGesture(String gestureId) {
        return byId.values().stream().filter(t -> t.available() && t.gesture().equals(gestureId)).findFirst();
    }

    /**
     * Every universal technique, including ones still awaiting rules, is a God of Jujutsu requirement
     * (spec 12: "Every new universal technique must be registered in the God completion checklist").
     */
    public List<String> godChecklist() {
        return List.copyOf(byId.keySet());
    }
}
