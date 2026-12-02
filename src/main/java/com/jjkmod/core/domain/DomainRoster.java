package com.jjkmod.core.domain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Domain Expansions loaded from {@code data/jjkmod/jujutsu/domains.json} (spec 10/11). */
public final class DomainRoster {
    /** Effective domain grades, weakest first (domain grade is independent of the caster's innate grade). */
    public enum Grade { GRADE_1, SPECIAL, CALAMITY, DIVINE }

    public static final Set<String> EFFECTS = Set.of("throne", "void", "void_enhanced", "slash", "love", "soul", "sentencing",
            "heat", "gamble", "shadow", "swarm");

    public record Domain(String id, String name, String innate, Grade grade, int refinement, int radius, String effect,
                         int color, String sign, Set<String> requiresForms) {
        /** The ability that casts it: innate/domain_<path>. */
        public String abilityId() {
            return innate + "/domain_" + id.substring(id.indexOf(':') + 1);
        }

        public boolean isThrone() {
            return "throne".equals(effect);
        }
    }

    private final Map<String, Domain> byId = new LinkedHashMap<>();

    public DomainRoster(List<Domain> domains) {
        for (Domain d : domains) {
            if (byId.put(d.id(), d) != null) throw new IllegalArgumentException("Duplicate domain " + d.id());
        }
    }

    private static DomainRoster defaults;

    public static synchronized DomainRoster defaults() {
        if (defaults == null) defaults = load("/data/jjkmod/jujutsu/domains.json");
        return defaults;
    }

    public static DomainRoster load(String path) {
        try (InputStream in = DomainRoster.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing " + path);
            return parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static DomainRoster parse(JsonObject root) {
        List<Domain> out = new ArrayList<>();
        for (JsonElement el : root.getAsJsonArray("domains")) {
            JsonObject o = el.getAsJsonObject();
            String id = o.get("id").getAsString();
            String effect = o.get("effect").getAsString();
            if (!EFFECTS.contains(effect)) throw new IllegalArgumentException(id + ": unknown domain effect " + effect);
            int refinement = o.get("refinement").getAsInt();
            if (refinement < 0 || refinement > 100) throw new IllegalArgumentException(id + ": refinement must be 0-100");
            Set<String> forms = o.has("requiresForm") ? Set.of(o.get("requiresForm").getAsString().split("\\|")) : Set.of();
            out.add(new Domain(id, o.get("name").getAsString(), o.get("innate").getAsString(),
                    Grade.valueOf(o.get("grade").getAsString().toUpperCase()), refinement, o.get("radius").getAsInt(), effect,
                    Integer.parseInt(o.get("color").getAsString(), 16), o.has("sign") ? o.get("sign").getAsString() : "cross_fingers",
                    forms));
        }
        return new DomainRoster(out);
    }

    public Optional<Domain> get(String id) {
        return Optional.ofNullable(id == null ? null : byId.get(id));
    }

    public List<Domain> all() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    public Optional<Domain> byAbility(String abilityId) {
        return byId.values().stream().filter(d -> d.abilityId().equals(abilityId)).findFirst();
    }
}
