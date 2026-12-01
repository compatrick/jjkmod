package com.jjkmod.core.ability;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.core.energy.CursedEnergy;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Transformations and the Heavenly Restriction stat table, loaded from forms.json. */
public final class Forms {
    public static final String PATH = "/data/jjkmod/jujutsu/forms.json";
    private static Forms defaults;

    /** Per-mode stats. Values default to "no change". */
    public record Stats(double speedMultiplier, double jumpBlocks, double fallReduction, double extraHealth,
                        double extraAttack, double attackMultiplier, double extraArmor) {
        public static final Stats NONE = new Stats(1, 0, 0, 0, 0, 1, 0);
    }

    public record Form(String id, String name, boolean major, String innate, int minFingers,
                       boolean blocksOtherTechniques, boolean nightVision, int regenAtFingers,
                       double adaptationMultiplier, boolean chainLightning, double scale, String particle,
                       Map<CursedEnergy.Mode, Stats> stats, Map<CursedEnergy.Mode, Integer> durationSeconds) {
        public Stats stats(CursedEnergy.Mode mode) { return stats.get(mode); }
        /** 0 = unlimited. */
        public int duration(CursedEnergy.Mode mode) { return durationSeconds.getOrDefault(mode, 0); }
    }

    private final Map<String, Form> forms = new LinkedHashMap<>();
    private final Map<CursedEnergy.Mode, Stats> restriction = new LinkedHashMap<>();
    private final Map<CursedEnergy.Mode, Integer> restrictionCooldown = new LinkedHashMap<>();

    public Forms(JsonObject root) {
        JsonObject fo = root.getAsJsonObject("forms");
        for (String id : fo.keySet()) {
            JsonObject o = fo.getAsJsonObject(id);
            Map<CursedEnergy.Mode, Stats> stats = new LinkedHashMap<>();
            Map<CursedEnergy.Mode, Integer> dur = new LinkedHashMap<>();
            for (CursedEnergy.Mode m : CursedEnergy.Mode.values()) {
                stats.put(m, readStats(o, m));
                dur.put(m, (int) pick(o, "durationSeconds", m, 0));
            }
            forms.put(id, new Form(id, o.get("name").getAsString(), o.has("major") && o.get("major").getAsBoolean(),
                    o.has("innate") ? o.get("innate").getAsString() : null,
                    o.has("minFingers") ? o.get("minFingers").getAsInt() : 0,
                    o.has("blocksOtherTechniques") && o.get("blocksOtherTechniques").getAsBoolean(),
                    o.has("nightVision") && o.get("nightVision").getAsBoolean(),
                    o.has("regenAtFingers") ? o.get("regenAtFingers").getAsInt() : -1,
                    o.has("adaptationMultiplier") ? o.get("adaptationMultiplier").getAsDouble() : 1,
                    o.has("chainLightning") && o.get("chainLightning").getAsBoolean(),
                    o.has("scale") ? o.get("scale").getAsDouble() : 1.0,
                    o.has("particle") ? o.get("particle").getAsString() : "white",
                    stats, dur));
        }
        JsonObject r = root.getAsJsonObject("restriction");
        for (CursedEnergy.Mode m : CursedEnergy.Mode.values()) {
            restriction.put(m, readStats(r, m));
            restrictionCooldown.put(m, (int) pick(r, "switchCooldownSeconds", m, 0));
        }
    }

    public static synchronized Forms defaults() {
        if (defaults == null) {
            InputStream in = Forms.class.getResourceAsStream(PATH);
            if (in == null) throw new IllegalStateException("Missing " + PATH);
            try (Reader rd = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                defaults = new Forms(JsonParser.parseReader(rd).getAsJsonObject());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return defaults;
    }

    private static int index(CursedEnergy.Mode m) {
        return switch (m) { case SURVIVAL -> 0; case HARDCORE -> 1; case CREATIVE -> 2; };
    }

    private static double pick(JsonObject o, String key, CursedEnergy.Mode m, double def) {
        if (!o.has(key)) return def;
        JsonArray a = o.getAsJsonArray(key);
        return a.get(index(m)).getAsDouble();
    }

    private static Stats readStats(JsonObject o, CursedEnergy.Mode m) {
        return new Stats(pick(o, "speed", m, 1), pick(o, "jumpBlocks", m, 0), pick(o, "fallReduction", m, 0),
                pick(o, "health", m, 0), pick(o, "attack", m, 0), pick(o, "attackMultiplier", m, 1), pick(o, "armor", m, 0));
    }

    public Optional<Form> get(String id) { return Optional.ofNullable(id == null ? null : forms.get(id)); }
    public Map<String, Form> all() { return java.util.Collections.unmodifiableMap(forms); }
    public Stats restriction(CursedEnergy.Mode m) { return restriction.get(m); }
    public int restrictionCooldownSeconds(CursedEnergy.Mode m) { return restrictionCooldown.get(m); }

    /** Totems of Undying are disabled (not consumed) only in major forms (spec 15). */
    public boolean totemsAllowed(String formId) {
        return get(formId).map(f -> !f.major()).orElse(true);
    }

    /**
     * Jump attribute value that reaches about {@code blocks} high. Vanilla 0.42 reaches ~1.25 blocks; height grows with
     * the square of the launch speed (fitted to vanilla drag), so v = sqrt(0.1416 * blocks).
     */
    public static double jumpStrengthFor(double blocks) {
        return Math.sqrt(0.1416 * Math.max(0, blocks));
    }
}
