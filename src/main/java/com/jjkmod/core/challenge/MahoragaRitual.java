package com.jjkmod.core.challenge;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;

/**
 * The Choosing Ritual for Divine Adaptation (spec 6). Anyone may perform it; owning Ten Shadows improves the odds
 * (it needn't be equipped). Rejections build an escalating patience meter; at the threshold Mahoraga attacks.
 * Creative never angers Mahoraga, even at 0% forced acceptance.
 *
 * <table>
 *   <tr><th>Mode</th><th>Without Ten Shadows</th><th>With</th><th>Rejections before hostility</th><th>Retry</th></tr>
 *   <tr><td>Creative</td><td colspan=2>test slider (default 100%)</td><td>never</td><td>none</td></tr>
 *   <tr><td>Survival</td><td>50%</td><td>75%</td><td>10</td><td>60 s</td></tr>
 *   <tr><td>Hardcore</td><td>35%</td><td>50%</td><td>5</td><td>120 s</td></tr>
 * </table>
 */
public final class MahoragaRitual {
    private MahoragaRitual() {}

    public static final String DIVINE_ADAPTATION = "jjkmod:divine_adaptation";
    public static final String TEN_SHADOWS = "jjkmod:ten_shadows";
    /** The wheel turns this long before Mahoraga decides. */
    public static final int RITUAL_TICKS = 5 * 20;
    /** Proposed (D-060): one rejection is forgiven per 10 minutes without a ritual. */
    public static final long PATIENCE_REGEN_TICKS = 10 * 60 * 20;
    /** Proposed (D-060): defeating an angry Mahoraga resets patience and adds this to the next ritual only. */
    public static final int DEFEAT_BONUS = 15;

    public static int baseChance(Mode mode, boolean tenShadows) {
        return switch (mode) {
            case CREATIVE -> 100;
            case SURVIVAL -> tenShadows ? 75 : 50;
            case HARDCORE -> tenShadows ? 50 : 35;
        };
    }

    /** @param override server/world override for Survival/Hardcore (null = table); creativeChance = Creative test slider */
    public static int chance(ProgressionData d, Mode mode, boolean tenShadows, Integer override, int creativeChance) {
        if (mode == Mode.CREATIVE) return clamp(creativeChance);
        int base = override != null ? clamp(override) : baseChance(mode, tenShadows);
        return clamp(base + Math.max(0, d.mahoragaBonus));
    }

    public static int threshold(Mode mode) {
        return switch (mode) {
            case CREATIVE -> Integer.MAX_VALUE;
            case SURVIVAL -> 10;
            case HARDCORE -> 5;
        };
    }

    public static long retryTicks(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case SURVIVAL -> 60 * 20;
            case HARDCORE -> 120 * 20;
        };
    }

    public enum Outcome { ACCEPTED, REJECTED, ENRAGED, COOLDOWN, ALREADY_OWNED }

    public static boolean owns(ProgressionData d, boolean creative) {
        return d.owned.contains(DIVINE_ADAPTATION) || (creative && d.creativeOwned.contains(DIVINE_ADAPTATION));
    }

    /** Patience slowly returns between rituals. */
    public static void regen(ProgressionData d, long now) {
        if (d.mahoragaRejections <= 0 || d.mahoragaLastRitual <= 0) return;
        long steps = (now - d.mahoragaLastRitual) / PATIENCE_REGEN_TICKS;
        if (steps > 0) {
            d.mahoragaRejections = (int) Math.max(0, d.mahoragaRejections - steps);
            d.mahoragaLastRitual += steps * PATIENCE_REGEN_TICKS;
        }
    }

    /** Checks the cooldown before Mahoraga is summoned (nothing changes). */
    public static Outcome precheck(ProgressionData d, Mode mode, long now) {
        boolean creative = mode == Mode.CREATIVE;
        if (owns(d, creative)) return Outcome.ALREADY_OWNED;
        if (!creative && now < d.mahoragaRetryAt) return Outcome.COOLDOWN;
        return null;
    }

    /** Mahoraga's decision at the end of the wheel turn. */
    public static Outcome decide(ProgressionData d, Mode mode, long now, boolean tenShadows, Integer override, int creativeChance, Rng rng) {
        Outcome pre = precheck(d, mode, now);
        if (pre != null) return pre;
        boolean creative = mode == Mode.CREATIVE;
        int chance = chance(d, mode, tenShadows, override, creativeChance);
        boolean accepted = rng.nextDouble() * 100 < chance;
        if (creative) {
            if (accepted) d.creativeOwned.add(DIVINE_ADAPTATION); // test unlock only; never angers Mahoraga
            return accepted ? Outcome.ACCEPTED : Outcome.REJECTED;
        }
        regen(d, now);
        d.mahoragaBonus = 0; // the defeat bonus applies to one ritual
        d.mahoragaLastRitual = now;
        if (accepted) {
            d.owned.add(DIVINE_ADAPTATION);
            d.mahoragaRejections = 0;
            if (d.equipped == null) d.equipped = DIVINE_ADAPTATION;
            return Outcome.ACCEPTED;
        }
        d.mahoragaRejections++;
        d.mahoragaRetryAt = now + retryTicks(mode);
        return d.mahoragaRejections >= threshold(mode) ? Outcome.ENRAGED : Outcome.REJECTED;
    }

    /** The player defeated the angry Mahoraga: patience resets and the next ritual gets +15%. No ownership. */
    public static void onDefeated(ProgressionData d) {
        d.mahoragaRejections = 0;
        d.mahoragaBonus = DEFEAT_BONUS;
    }

    /** The fight ended without a win (death, logout, fled): Mahoraga calms down to half patience. */
    public static void onFightAbandoned(ProgressionData d, Mode mode) {
        d.mahoragaRejections = Math.max(0, threshold(mode) / 2);
    }

    /** Mahoraga boss health (proposed, D-060). */
    public static double bossHealth(Mode mode) {
        return mode == Mode.HARDCORE ? 600 : 400;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }
}
