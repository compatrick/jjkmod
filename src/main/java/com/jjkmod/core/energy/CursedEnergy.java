package com.jjkmod.core.energy;

import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.spin.ProgressionData;

/**
 * Cursed energy rules (spec section 13). One shared reserve; values are proposed tuning defaults.
 */
public final class CursedEnergy {
    private CursedEnergy() {}

    public enum Mode { CREATIVE, SURVIVAL, HARDCORE }

    /** Passive regeneration, fraction of max per second. */
    public static final double SURVIVAL_PASSIVE = 0.02, HARDCORE_PASSIVE = 0.01;
    /** Focused recharge (both palms up / key held), fraction of max per second. */
    public static final double SURVIVAL_FOCUSED = 0.05, HARDCORE_FOCUSED = 0.03;
    /** "Combat reduces regen": multiplier while in combat (proposed, D-023). */
    public static final double COMBAT_MULTIPLIER = 0.5;
    /** Ticks after dealing/taking damage that still count as combat (5 s). */
    public static final int COMBAT_TICKS = 100;
    /** Upper bound for permanently earned capacity until the final formula is defined (proposed, D-023). */
    public static final double MAX_EARNED_CAPACITY = 20000;

    /** Proposed standard costs (spec section 13), for reference by later phases and tests. */
    public static final double COST_BASIC = 100, COST_STANDARD = 250;

    /** Base capacity of the equipped innate's grade plus earned capacity. No innate: only earned capacity. */
    public static double maxCapacity(Grade grade, double earned) {
        return (grade == null ? 0 : grade.baseEnergy()) + Math.max(0, earned);
    }

    public static double regenPerTick(double max, Mode mode, boolean focused, boolean inCombat) {
        if (mode == Mode.CREATIVE || max <= 0) return 0;
        double perSecond = switch (mode) {
            case HARDCORE -> focused ? HARDCORE_FOCUSED : HARDCORE_PASSIVE;
            default -> focused ? SURVIVAL_FOCUSED : SURVIVAL_PASSIVE;
        };
        double mult = inCombat ? COMBAT_MULTIPLIER : 1.0;
        return max * perSecond * mult / 20.0;
    }

    /** Advances regeneration by one tick and clamps to [0, max]. */
    public static void tick(ProgressionData d, double max, Mode mode, boolean focused, boolean inCombat) {
        if (mode == Mode.CREATIVE) return; // infinite: never drains, nothing to regenerate
        double regen = regenPerTick(max, mode, focused, inCombat) * com.jjkmod.core.vow.VowRules.regenFactor(d, false); // "Energy Sacrifice"
        d.energy = clamp(d.energy + regen, max);
    }

    /** Spends energy if available. Creative never drains. */
    public static boolean trySpend(ProgressionData d, double amount, double max, Mode mode) {
        if (amount < 0) throw new IllegalArgumentException("negative cost");
        if (mode == Mode.CREATIVE) return true;
        d.energy = clamp(d.energy, max);
        if (d.energy + 1e-9 < amount) return false;
        d.energy -= amount;
        return true;
    }

    /** Permanently raises capacity (curse defeats, missions, fingers). Does not refill. Returns the amount added. */
    public static double addEarnedCapacity(ProgressionData d, double amount) {
        if (amount <= 0) return 0;
        double before = d.earnedCapacity;
        d.earnedCapacity = Math.min(MAX_EARNED_CAPACITY, d.earnedCapacity + amount);
        return d.earnedCapacity - before;
    }

    private static double clamp(double v, double max) {
        return Math.max(0, Math.min(max, v));
    }
}
