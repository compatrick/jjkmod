package com.jjkmod.core.vow;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * Binding Vows (spec 18): a cost accepted in exchange for a benefit. All numbers are PROPOSED (D-090).
 *
 * <ul>
 *   <li>Learned from vow scrolls found in chests (Creative can test every vow without scrolls).</li>
 *   <li>Sworn from the Binding Vows screen after an explicit confirmation showing the cost and the benefit.</li>
 *   <li>At most {@link #MAX_ACTIVE} at once, each vow once.</li>
 *   <li>Anti-exploit (spec: "prevent toggling to restore health/CE or reset cooldowns"): a vow must be held for
 *   {@link #MIN_HOLD_TICKS} before it can be broken; breaking one drains all cursed energy and blocks swearing any vow
 *   for {@link #lockTicks}; swearing or breaking never raises current health or energy and never touches cooldowns.</li>
 *   <li>Creative: swear and break freely (no hold, no penalty); Creative vows are separate from earned ones and are
 *   cleared on leaving Creative.</li>
 * </ul>
 */
public final class VowRules {
    private VowRules() {}

    public static final int MAX_ACTIVE = 2;
    public static final long MIN_HOLD_TICKS = 5 * 60 * 20;

    public enum Vow {
        GLASS_CANNON("glass_cannon"),
        ENERGY_SACRIFICE("energy_sacrifice"),
        LAST_STAND("last_stand"),
        DOMAIN_SPECIALIST("domain_specialist"),
        MAXIMUM_OUTPUT("maximum_output");

        public final String id;

        Vow(String id) {
            this.id = id;
        }

        public static Optional<Vow> byId(String id) {
            return Arrays.stream(values()).filter(v -> v.id.equals(id)).findFirst();
        }
    }

    // Glass Cannon
    public static final double GLASS_HEALTH_FACTOR = 0.5, GLASS_DAMAGE = 1.3;
    // Energy Sacrifice
    public static final double SACRIFICE_REGEN = 0.6, SACRIFICE_CAPACITY = 1.25;
    // Last Stand
    public static final double LAST_STAND_HEALTH = 0.3, LAST_STAND_DAMAGE = 1.5;
    // Domain Specialist
    public static final double SPECIALIST_COOLDOWN = 1.5, SPECIALIST_DURATION = 1.3;
    // Maximum Output
    public static final double OUTPUT_CHARGE = 1.5, OUTPUT_DAMAGE = 1.25;

    /** Ticks a broken vow blocks new vows: 10 minutes (Survival), 30 minutes (Hardcore), none in Creative. */
    public static long lockTicks(CursedEnergy.Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case SURVIVAL -> 10 * 60 * 20;
            case HARDCORE -> 30 * 60 * 20;
        };
    }

    static boolean creative(CursedEnergy.Mode mode) {
        return mode == CursedEnergy.Mode.CREATIVE;
    }

    /** The vows in effect for this mode (Creative uses its own set). */
    public static Set<String> active(ProgressionData d, boolean creative) {
        return creative ? d.creativeVows : d.vows;
    }

    public static boolean has(ProgressionData d, boolean creative, Vow v) {
        return active(d, creative).contains(v.id);
    }

    public static boolean known(ProgressionData d, boolean creative, String id) {
        return Vow.byId(id).isPresent() && (creative || d.vowsKnown.contains(id));
    }

    public enum Learn { LEARNED, ALREADY_KNOWN, UNKNOWN, CREATIVE }

    /** A vow scroll. Creative already knows every vow, so the scroll isn't used up there. */
    public static Learn learn(ProgressionData d, String id, boolean creative) {
        if (Vow.byId(id).isEmpty()) return Learn.UNKNOWN;
        if (creative) return Learn.CREATIVE;
        return d.vowsKnown.add(id) ? Learn.LEARNED : Learn.ALREADY_KNOWN;
    }

    public enum Result { OK, UNKNOWN, NOT_KNOWN, ALREADY_SWORN, TOO_MANY, LOCKED, NOT_SWORN, TOO_SOON }

    public static Result swear(ProgressionData d, String id, CursedEnergy.Mode mode, long now) {
        boolean c = creative(mode);
        if (Vow.byId(id).isEmpty()) return Result.UNKNOWN;
        if (!known(d, c, id)) return Result.NOT_KNOWN;
        Set<String> act = active(d, c);
        if (act.contains(id)) return Result.ALREADY_SWORN;
        if (act.size() >= MAX_ACTIVE) return Result.TOO_MANY;
        if (!c && now < d.vowLockUntil) return Result.LOCKED;
        act.add(id);
        if (!c) d.vowSince.put(id, now);
        return Result.OK;
    }

    /** Breaking: allowed after the minimum hold; drains all cursed energy and locks new vows (not in Creative). */
    public static Result breakVow(ProgressionData d, String id, CursedEnergy.Mode mode, long now) {
        boolean c = creative(mode);
        Set<String> act = active(d, c);
        if (!act.contains(id)) return Result.NOT_SWORN;
        if (!c) {
            long since = d.vowSince.getOrDefault(id, 0L);
            if (now - since < MIN_HOLD_TICKS) return Result.TOO_SOON;
        }
        act.remove(id);
        d.vowSince.remove(id);
        if (!c) {
            d.energy = 0;
            d.vowLockUntil = now + lockTicks(mode);
        }
        return Result.OK;
    }

    /** Ticks left before a sworn vow may be broken (0 = now). */
    public static long holdLeft(ProgressionData d, String id, long now) {
        return Math.max(0, d.vowSince.getOrDefault(id, now) + MIN_HOLD_TICKS - now);
    }

    // ------------------------------------------------------------------ effects

    /** Multiplier on damage the player deals, given their current health fraction. */
    public static double damageMultiplier(ProgressionData d, boolean creative, double healthFraction) {
        double m = 1;
        if (has(d, creative, Vow.GLASS_CANNON)) m *= GLASS_DAMAGE;
        if (has(d, creative, Vow.LAST_STAND) && healthFraction <= LAST_STAND_HEALTH) m *= LAST_STAND_DAMAGE;
        return m;
    }

    /** Max-health multiplier (applied as an attribute modifier). */
    public static double maxHealthFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.GLASS_CANNON) ? GLASS_HEALTH_FACTOR : 1;
    }

    public static double capacityFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.ENERGY_SACRIFICE) ? SACRIFICE_CAPACITY : 1;
    }

    public static double regenFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.ENERGY_SACRIFICE) ? SACRIFICE_REGEN : 1;
    }

    public static boolean rctAllowed(ProgressionData d, boolean creative) {
        return !has(d, creative, Vow.LAST_STAND);
    }

    public static double domainDurationFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.DOMAIN_SPECIALIST) ? SPECIALIST_DURATION : 1;
    }

    public static double domainCooldownFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.DOMAIN_SPECIALIST) ? SPECIALIST_COOLDOWN : 1;
    }

    public static double chargeFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.MAXIMUM_OUTPUT) ? OUTPUT_CHARGE : 1;
    }

    public static double chargedDamageFactor(ProgressionData d, boolean creative) {
        return has(d, creative, Vow.MAXIMUM_OUTPUT) ? OUTPUT_DAMAGE : 1;
    }

    /** Leaving Creative drops Creative vows (they were only tests). */
    public static void onLeaveCreative(ProgressionData d) {
        d.creativeVows.clear();
    }
}
