package com.jjkmod.core.ability;

import java.util.List;
import java.util.Set;

/**
 * An innate ability (spec section 4). Ids are {@code <innate id>/<local id>}, e.g. {@code jjkmod:limitless/blue}.
 *
 * @param sign          sign template id (see sign_templates.json)
 * @param cost          base cursed-energy cost (Survival)
 * @param cooldown      base cooldown in seconds (Survival)
 * @param minFingers    Sukuna's Vessel finger threshold (0 = none)
 * @param requiresForms forms the caster must be in (empty = any)
 */
public record Ability(String id, String innate, String name, String sign, double cost, double cooldown,
                      String description, List<Effect> effects, int minFingers, Set<String> requiresForms) {

    public boolean isTransform() {
        return effects.stream().anyMatch(e -> e.type().equals("transform"));
    }

    /** The form a transform ability toggles, or null. */
    public String transformForm() {
        return effects.stream().filter(e -> e.type().equals("transform")).map(e -> e.str("form", "none")).findFirst().orElse(null);
    }

    /** Local part of the id (after the slash). */
    public String localId() {
        return id.substring(id.indexOf('/') + 1);
    }
}
