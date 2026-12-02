package com.jjkmod.core.ability;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.core.gesture.GestureRegistry;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Innate ability sheets plus the sign templates they use. Also generates each ability's gesture definition, in the
 * gesture category {@code innate:<innate id>} so only the active innate's signs are live.
 */
public final class AbilityRoster {
    public static final String ABILITIES = "/data/jjkmod/jujutsu/abilities.json";
    public static final String TEMPLATES = "/data/jjkmod/jujutsu/sign_templates.json";
    private static AbilityRoster defaults;

    private final Map<String, Ability> byId = new LinkedHashMap<>();
    private final Map<String, List<Ability>> byInnate = new LinkedHashMap<>();
    private final Map<String, JsonObject> templates = new LinkedHashMap<>();

    public AbilityRoster(JsonObject abilitiesRoot, JsonObject templatesRoot) {
        this(abilitiesRoot, templatesRoot, null);
    }

    /** @param domains Domain Expansions to add as cast abilities on their innates (one source of truth: domains.json) */
    public AbilityRoster(JsonObject abilitiesRoot, JsonObject templatesRoot, com.jjkmod.core.domain.DomainRoster domains) {
        JsonObject tpl = templatesRoot.getAsJsonObject("templates");
        for (String k : tpl.keySet()) templates.put(k, tpl.getAsJsonObject(k));

        JsonObject innates = abilitiesRoot.getAsJsonObject("innates").deepCopy();
        if (domains != null) {
            for (var dom : domains.all()) {
                JsonObject a = new JsonObject();
                a.addProperty("id", dom.abilityId().substring(dom.innate().length() + 1));
                a.addProperty("name", "Domain Expansion: " + dom.name());
                a.addProperty("sign", dom.sign());
                a.addProperty("cost", 0); // domain cost, duration and cooldown follow DomainRules (spec 10)
                a.addProperty("cooldown", 0);
                if (!dom.requiresForms().isEmpty()) a.addProperty("requiresForm", String.join("|", dom.requiresForms()));
                a.addProperty("desc", dom.grade().name().replace('_', ' ') + " domain, refinement " + dom.refinement()
                        + ", radius " + dom.radius() + ". Recast in Creative to dismiss.");
                com.google.gson.JsonArray effects = new com.google.gson.JsonArray();
                JsonObject e = new JsonObject();
                e.addProperty("type", "domain");
                e.addProperty("domain", dom.id());
                effects.add(e);
                a.add("effects", effects);
                if (!innates.has(dom.innate())) innates.add(dom.innate(), new com.google.gson.JsonArray());
                innates.getAsJsonArray(dom.innate()).add(a);
            }
        }
        for (String innate : innates.keySet()) {
            List<Ability> list = new ArrayList<>();
            for (JsonElement e : innates.getAsJsonArray(innate)) {
                Ability a = parse(innate, e.getAsJsonObject());
                if (byId.putIfAbsent(a.id(), a) != null) throw new IllegalArgumentException("Duplicate ability " + a.id());
                if (!templates.containsKey(a.sign())) throw new IllegalArgumentException(a.id() + ": unknown sign " + a.sign());
                for (Effect ef : a.effects()) {
                    if (!Effect.TYPES.contains(ef.type())) throw new IllegalArgumentException(a.id() + ": unknown effect " + ef.type());
                }
                if (a.cost() < 0 || a.cooldown() < 0) throw new IllegalArgumentException(a.id() + ": negative cost/cooldown");
                list.add(a);
            }
            byInnate.put(innate, List.copyOf(list));
        }
    }

    private static Ability parse(String innate, JsonObject o) {
        String local = o.get("id").getAsString();
        List<Effect> effects = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("effects")) {
            JsonObject eo = e.getAsJsonObject();
            effects.add(new Effect(eo.get("type").getAsString(), eo));
        }
        Set<String> forms = new LinkedHashSet<>();
        if (o.has("requiresForm")) Collections.addAll(forms, o.get("requiresForm").getAsString().split("\\|"));
        return new Ability(innate + "/" + local, innate, o.get("name").getAsString(), o.get("sign").getAsString(),
                o.get("cost").getAsDouble(), o.get("cooldown").getAsDouble(), o.get("desc").getAsString(),
                List.copyOf(effects), o.has("minFingers") ? o.get("minFingers").getAsInt() : 0, Set.copyOf(forms));
    }

    public static synchronized AbilityRoster defaults() {
        if (defaults == null) defaults = new AbilityRoster(read(ABILITIES), read(TEMPLATES), com.jjkmod.core.domain.DomainRoster.defaults());
        return defaults;
    }

    private static JsonObject read(String path) {
        InputStream in = AbilityRoster.class.getResourceAsStream(path);
        if (in == null) throw new IllegalStateException("Missing " + path);
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path, e);
        }
    }

    public Optional<Ability> get(String id) { return Optional.ofNullable(id == null ? null : byId.get(id)); }
    public List<Ability> forInnate(String innate) { return byInnate.getOrDefault(innate, List.of()); }
    public Set<String> innatesWithSheets() { return Collections.unmodifiableSet(byInnate.keySet()); }
    public List<Ability> all() { return List.copyOf(byId.values()); }
    public Optional<JsonObject> template(String id) { return Optional.ofNullable(templates.get(id)); }

    public static String category(String innate) {
        return "innate:" + innate;
    }

    /** Builds the gesture definition JSON for an ability from its sign template. */
    public JsonObject gestureJson(Ability a) {
        JsonObject t = templates.get(a.sign());
        JsonObject g = new JsonObject();
        g.addProperty("id", a.id());
        g.addProperty("category", category(a.innate()));
        g.addProperty("type", "hold");
        g.addProperty("holdTicks", t.get("hold").getAsInt());
        g.addProperty("rearmTicks", 6);
        if (t.has("maxHandDistance")) g.add("maxHandDistance", t.get("maxHandDistance"));
        if (t.has("minHandDistance")) g.add("minHandDistance", t.get("minHandDistance"));
        g.add("hands", t.getAsJsonObject("hands").deepCopy());
        JsonObject guide = new JsonObject();
        guide.addProperty("name", a.name());
        guide.addProperty("instructions", t.get("text").getAsString() + " " + a.description());
        guide.addProperty("controller", "Jujutsu Menu (Grip) > Abilities, point at " + a.name() + " and press Trigger.");
        guide.addProperty("desktop", "Jujutsu Menu (R) > Abilities > Cast, or select it and press V.");
        g.add("guide", guide);
        return g;
    }

    /** Registers every ability's gesture into {@code reg}. */
    public void registerGestures(GestureRegistry reg) {
        for (Ability a : byId.values()) reg.register(GestureRegistry.parse(gestureJson(a)));
    }
}
