package com.jjkmod.core.domain;

import com.jjkmod.core.domain.DomainRoster.Domain;
import com.jjkmod.core.domain.DomainRoster.Grade;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;

/**
 * Domain Expansion rules (spec 10/11). Pure: the server supplies time, mode and the active-domain state.
 *
 * <ul>
 *   <li>Independent cooldown per domain (keyed by domain id, so switching innate never resets it): Creative none,
 *       Survival 2 min, Hardcore 5 min. It starts when the domain (or its clash) ends.</li>
 *   <li>One active owned domain at a time outside Creative; never recast during an unresolved clash.</li>
 *   <li>Cost (proposed D-068): a typical domain 2500 (Hardcore x1.25); Throne of Eternity 50% / 75% of max; Creative free.</li>
 *   <li>Duration (proposed): Survival 30 s, Hardcore 20 s; Throne 60 s / 30 s; Creative unlimited (recast to dismiss).</li>
 *   <li>Divine Authority: every domain God casts is Divine Grade, even untransformed.</li>
 * </ul>
 */
public final class DomainRules {
    private DomainRules() {}

    public static final double TYPICAL_COST = 2500;
    public static final double HARDCORE_COST = 1.25;

    public static String cooldownKey(Domain d) {
        return "domain:" + d.id();
    }

    public static long cooldownTicks(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case SURVIVAL -> 2 * 60 * 20;
            case HARDCORE -> 5 * 60 * 20;
        };
    }

    /** Ticks the domain lasts, or -1 for unlimited (Creative). */
    public static long durationTicks(Domain d, Mode mode) {
        if (mode == Mode.CREATIVE) return -1;
        if (d.isThrone()) return mode == Mode.HARDCORE ? 30 * 20 : 60 * 20;
        return mode == Mode.HARDCORE ? 20 * 20 : 30 * 20;
    }

    public static double cost(Domain d, Mode mode, double max) {
        if (mode == Mode.CREATIVE) return 0;
        if (d.isThrone()) return max * (mode == Mode.HARDCORE ? 0.75 : 0.5);
        return mode == Mode.HARDCORE ? TYPICAL_COST * HARDCORE_COST : TYPICAL_COST;
    }

    /** Divine Authority: God's domains are always Divine Grade. */
    public static Grade effectiveGrade(Domain d, boolean casterIsGod) {
        return casterIsGod ? Grade.DIVINE : d.grade();
    }

    public enum Check { OK, COOLDOWN, NO_ENERGY, ALREADY_ACTIVE, IN_CLASH, FORM_REQUIRED }

    /**
     * @param ownsActiveDomain the caster already has a domain up
     * @param inClash          the caster's domain is in an unresolved clash
     */
    public static Check check(ProgressionData d, Domain dom, Mode mode, long now, double max, boolean ownsActiveDomain, boolean inClash) {
        if (inClash) return Check.IN_CLASH;
        if (!dom.requiresForms().isEmpty() && (d.form == null || !dom.requiresForms().contains(d.form))) return Check.FORM_REQUIRED;
        if (mode == Mode.CREATIVE) return Check.OK;
        if (ownsActiveDomain) return Check.ALREADY_ACTIVE;
        Long ready = d.cooldowns.get(cooldownKey(dom));
        if (ready != null && ready > now) return Check.COOLDOWN;
        if (d.energy + 1e-9 < cost(dom, mode, max)) return Check.NO_ENERGY;
        return Check.OK;
    }

    /** Pays on cast (no-op in Creative). */
    public static boolean pay(ProgressionData d, Domain dom, Mode mode, double max) {
        if (mode == Mode.CREATIVE) return true;
        return CursedEnergy.trySpend(d, cost(dom, mode, max), max, mode);
    }

    /** Starts the cooldown when the domain ends (however it ends: timeout, dismissal, lost clash, death). */
    public static void onEnded(ProgressionData d, Domain dom, Mode mode, long now) {
        long cd = mode == Mode.HARDCORE && com.jjkmod.core.divine.GodRules.mortal(d)
                ? com.jjkmod.core.divine.GodRules.MORTAL_DOMAIN_COOLDOWN_TICKS : cooldownTicks(mode);
        if (cd > 0) d.cooldowns.put(cooldownKey(dom), now + cd);
    }

    /** How long a sure-hit blocked by Simple Domain wears it down, by the attacking domain's grade (proposed). */
    public static long simpleDomainDrainTicks(Grade g) {
        return switch (g) {
            case GRADE_1 -> 10;
            case SPECIAL -> 20;
            case CALAMITY -> 30;
            case DIVINE -> 40;
        };
    }
}
