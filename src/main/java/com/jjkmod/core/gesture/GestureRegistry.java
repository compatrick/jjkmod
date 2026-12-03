package com.jjkmod.core.gesture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandRole;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Data-driven gesture registry (spec sections 2 and 2.1). Definitions are loaded from JSON so gameplay,
 * tutorials and the Hand Sign Guide all share one source of truth.
 */
public final class GestureRegistry {
    public static final String DEFAULT_INDEX = "/assets/jjkmod/gestures/index.json";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private final Map<String, GestureDefinition> gestures = new LinkedHashMap<>();

    public void register(GestureDefinition def) {
        if (!ID.matcher(def.id()).matches()) throw new GestureFormatException("Invalid gesture id '" + def.id() + "'");
        if (gestures.putIfAbsent(def.id(), def) != null) {
            throw new GestureFormatException("Duplicate gesture id '" + def.id() + "'");
        }
    }

    public Optional<GestureDefinition> get(String id) { return Optional.ofNullable(gestures.get(id)); }
    public Collection<GestureDefinition> all() { return Collections.unmodifiableCollection(gestures.values()); }
    public int size() { return gestures.size(); }

    /** Loads every file listed in an index resource from the classpath. */
    public static GestureRegistry loadFromClasspath(String indexPath) {
        GestureRegistry reg = new GestureRegistry();
        JsonObject index = readResource(indexPath).getAsJsonObject();
        String dir = indexPath.substring(0, indexPath.lastIndexOf('/') + 1);
        for (JsonElement file : index.getAsJsonArray("files")) {
            String path = dir + file.getAsString();
            JsonObject root = readResource(path).getAsJsonObject();
            for (JsonElement g : root.getAsJsonArray("gestures")) {
                try {
                    reg.register(parse(g.getAsJsonObject()));
                } catch (RuntimeException e) {
                    throw new GestureFormatException("In " + path + ": " + e.getMessage(), e);
                }
            }
        }
        return reg;
    }

    public static GestureRegistry loadDefault() {
        return loadFromClasspath(DEFAULT_INDEX);
    }

    /** Base gestures plus every innate ability's sign (generated from the ability sheets). */
    public static GestureRegistry full() {
        GestureRegistry reg = loadDefault();
        com.jjkmod.core.ability.AbilityRoster.defaults().registerGestures(reg);
        return reg;
    }

    private static JsonElement readResource(String path) {
        InputStream in = GestureRegistry.class.getResourceAsStream(path);
        if (in == null) throw new GestureFormatException("Missing gesture resource " + path);
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r);
        } catch (IOException e) {
            throw new GestureFormatException("Could not read " + path, e);
        }
    }

    // ---------------------------------------------------------------- parsing

    public static GestureDefinition parse(JsonObject o) {
        String id = str(o, "id", null);
        if (id == null) throw new GestureFormatException("Gesture is missing 'id'");
        GestureType type = enumOf(GestureType.class, str(o, "type", "hold"), "type");
        int hold = integer(o, "holdTicks", 1);
        int rearm = integer(o, "rearmTicks", 0);
        int grace = integer(o, "graceTicks", type == GestureType.CONTINUOUS ? 2 : 0);
        if (hold < 1) throw new GestureFormatException(id + ": holdTicks must be >= 1");
        if (rearm < 0 || grace < 0) throw new GestureFormatException(id + ": rearmTicks/graceTicks must be >= 0");

        JsonObject hands = o.has("hands") ? o.getAsJsonObject("hands") : new JsonObject();
        HandConstraint main = hands.has("main") ? parseHand(id, hands.getAsJsonObject("main")) : null;
        HandConstraint off = hands.has("off") ? parseHand(id, hands.getAsJsonObject("off")) : null;
        HandConstraint either = hands.has("either") ? parseHand(id, hands.getAsJsonObject("either")) : null;
        for (String k : hands.keySet()) {
            if (!k.equals("main") && !k.equals("off") && !k.equals("either")) {
                throw new GestureFormatException(id + ": unknown hand key '" + k + "' (use main/off/either)");
            }
        }
        if (main == null && off == null && either == null) throw new GestureFormatException(id + ": no hand constraints");
        if (either != null && (main != null || off != null)) {
            throw new GestureFormatException(id + ": 'either' cannot be combined with 'main'/'off'");
        }
        double maxDist = o.has("maxHandDistance") ? o.get("maxHandDistance").getAsDouble() : Double.NaN;
        double minDist = o.has("minHandDistance") ? o.get("minHandDistance").getAsDouble() : Double.NaN;
        if ((!Double.isNaN(maxDist) || !Double.isNaN(minDist)) && (main == null || off == null)) {
            throw new GestureFormatException(id + ": hand distance limits require both main and off hands");
        }
        if (!Double.isNaN(maxDist) && !Double.isNaN(minDist) && minDist >= maxDist) {
            throw new GestureFormatException(id + ": minHandDistance must be below maxHandDistance");
        }

        JsonObject guide = o.has("guide") ? o.getAsJsonObject("guide") : new JsonObject();
        String name = str(guide, "name", id);
        return new GestureDefinition(id, str(o, "category", "general"), type, hold, rearm, grace, main, off, either,
                maxDist, minDist, name, str(guide, "instructions", ""), str(guide, "controller", ""), str(guide, "desktop", ""));
    }

    private static HandConstraint parseHand(String id, JsonObject h) {
        Map<Finger, FingerState> fingers = new EnumMap<>(Finger.class);
        if (h.has("fingers")) {
            JsonObject fo = h.getAsJsonObject("fingers");
            // "all" is a default; explicit fingers override it regardless of JSON key order.
            if (fo.has("all")) {
                FingerState all = enumOf(FingerState.class, fo.get("all").getAsString(), id + " finger state");
                // "all" means index to pinky: the thumb is the least reliable finger under optical tracking (D-077).
                for (Finger f : Finger.values()) if (f != Finger.THUMB) fingers.put(f, all);
            }
            for (String k : fo.keySet()) {
                if (k.equals("all")) continue;
                fingers.put(enumOf(Finger.class, k, id + " finger"),
                        enumOf(FingerState.class, fo.get(k).getAsString(), id + " finger state"));
            }
        }
        Finger pinch = null;
        if (h.has("pinch")) {
            String p = h.get("pinch").getAsString();
            if (p.equalsIgnoreCase("none")) {
                pinch = HandConstraint.NO_PINCH;
            } else {
                pinch = enumOf(Finger.class, p, id + " pinch");
                if (pinch == Finger.THUMB) throw new GestureFormatException(id + ": cannot pinch the thumb with itself");
            }
        }
        Zone zone = enumOf(Zone.class, str(h, "zone", "any"), id + " zone");
        PalmDirection palm = enumOf(PalmDirection.class, str(h, "palm", "any"), id + " palm");
        MotionKind motion = MotionKind.ANY;
        double min = 0, max = Double.MAX_VALUE;
        if (h.has("motion")) {
            JsonObject m = h.getAsJsonObject("motion");
            motion = enumOf(MotionKind.class, str(m, "kind", "any"), id + " motion");
            min = m.has("minSpeed") ? m.get("minSpeed").getAsDouble() : 0;
            max = m.has("maxSpeed") ? m.get("maxSpeed").getAsDouble() : Double.MAX_VALUE;
            if (motion == MotionKind.STILL && !m.has("maxSpeed")) max = 0.15;
            if (motion != MotionKind.STILL && motion != MotionKind.ANY && min <= 0) {
                throw new GestureFormatException(id + ": motion '" + motion + "' requires minSpeed > 0");
            }
        }
        return new HandConstraint(fingers, pinch, zone, palm, motion, min, max);
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) ? o.get(key).getAsString() : def;
    }

    private static int integer(JsonObject o, String key, int def) {
        return o.has(key) ? o.get(key).getAsInt() : def;
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, String value, String what) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new GestureFormatException("Unknown " + what + " '" + value + "'");
        }
    }

    // ---------------------------------------------------------------- conflicts

    /** A pair of gestures that a single pose could satisfy at the same time. */
    public record Conflict(String first, String second) {}

    /**
     * Statically finds gesture pairs that could match simultaneously on a shared hand. The shipped registry must
     * have none (spec: "Every gesture has a unique action in context"); the recognizer additionally refuses to fire
     * anything when two gestures match at runtime.
     */
    public List<Conflict> findConflicts() {
        List<GestureDefinition> list = new ArrayList<>(gestures.values());
        List<Conflict> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            for (int j = i + 1; j < list.size(); j++) {
                if (couldConflict(list.get(i), list.get(j))) out.add(new Conflict(list.get(i).id(), list.get(j).id()));
            }
        }
        return out;
    }

    /**
     * Gestures of two different innates are never live together (only the equipped or channelled innate's signs are
     * enabled), so they may reuse shapes. Everything else is always live and must stay unique.
     */
    static boolean neverLiveTogether(GestureDefinition a, GestureDefinition b) {
        return a.category().startsWith("innate:") && b.category().startsWith("innate:") && !a.category().equals(b.category());
    }

    static boolean couldConflict(GestureDefinition a, GestureDefinition b) {
        if (neverLiveTogether(a, b)) return false;
        // Interaction gestures (use/attack) are deliberately loose and yield to any more specific sign on the same hand
        // (the recognizer always picks the more specific match), so that overlap isn't an ambiguity.
        if ("interact".equals(a.category()) && b.specificity() > a.specificity()) return false;
        if ("interact".equals(b.category()) && a.specificity() > b.specificity()) return false;
        // A two-handed sign only wins when BOTH hands match, and then it is the more specific match (the recognizer
        // picks it deterministically); a one-handed sign done with one hand never triggers the two-handed one.
        if (a.twoHanded() != b.twoHanded()) {
            GestureDefinition two = a.twoHanded() ? a : b, one = a.twoHanded() ? b : a;
            if (two.specificity() > one.specificity()) return false;
        }
        for (Map<HandRole, HandConstraint> ra : assignments(a)) {
            for (Map<HandRole, HandConstraint> rb : assignments(b)) {
                boolean shared = false;
                boolean compatible = true;
                for (HandRole role : HandRole.values()) {
                    HandConstraint ca = ra.get(role), cb = rb.get(role);
                    if (ca != null && cb != null) {
                        shared = true;
                        if (!ca.couldOverlap(cb)) { compatible = false; break; }
                    }
                }
                if (shared && compatible) return true;
            }
        }
        return false;
    }

    /** Possible role assignments: 'either' gestures may be performed with the main or the off hand. */
    private static List<Map<HandRole, HandConstraint>> assignments(GestureDefinition g) {
        List<Map<HandRole, HandConstraint>> out = new ArrayList<>();
        HandConstraint single = g.main() != null && g.off() == null ? g.main() : g.off() != null && g.main() == null ? g.off() : null;
        if (single != null && !GestureRecognizer.roleBound(g)) {
            out.add(Map.of(HandRole.MAIN, single));
            out.add(Map.of(HandRole.OFF, single));
            return out;
        }
        if (g.either() != null) {
            for (HandRole r : HandRole.values()) {
                Map<HandRole, HandConstraint> m = new EnumMap<>(HandRole.class);
                m.put(r, g.either());
                out.add(m);
            }
        } else {
            Map<HandRole, HandConstraint> m = new EnumMap<>(HandRole.class);
            if (g.main() != null) m.put(HandRole.MAIN, g.main());
            if (g.off() != null) m.put(HandRole.OFF, g.off());
            out.add(m);
        }
        return out;
    }

    /** Helper used by tests and tools: JSON array of ids. */
    public JsonArray idsAsJson() {
        JsonArray a = new JsonArray();
        gestures.keySet().forEach(a::add);
        return a;
    }
}
