package com.jjkmod.core.challenge;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;

/**
 * The 200% Hollow Purple (spec 7), separate from the ordinary Purple. Survival and Hardcore have the same radius and
 * visuals; Hardcore pays more and waits longer. Cost is taken on release; cooldown starts on release.
 *
 * <table>
 *   <tr><th></th><th>Creative</th><th>Survival</th><th>Hardcore</th></tr>
 *   <tr><td>Charge</td><td>30 s</td><td>45 s</td><td>60 s</td></tr>
 *   <tr><td>Radius</td><td>configurable, up to 200</td><td>50</td><td>50</td></tr>
 *   <tr><td>Cost</td><td>none</td><td>75% of max</td><td>90% of max</td></tr>
 *   <tr><td>Cooldown</td><td>none</td><td>5 min</td><td>10 min</td></tr>
 * </table>
 */
public final class Purple200 {
    private Purple200() {}

    public static final String ID = "jjkmod:purple_200";
    public static final int RADIUS = 50;
    public static final int MAX_CREATIVE_RADIUS = 200;
    /** Toji challenge finisher: free, safe and quick (proposed 5 s, D-059). */
    public static final int TUTORIAL_CHARGE_TICKS = 5 * 20;
    /** A full charge is held this long waiting for release; then it fizzles harmlessly (nothing is paid). */
    public static final int HOLD_TICKS = 15 * 20;

    public static int chargeTicks(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 30 * 20;
            case SURVIVAL -> 45 * 20;
            case HARDCORE -> 60 * 20;
        };
    }

    public static int radius(Mode mode, int creativeRadius) {
        return mode == Mode.CREATIVE ? Math.max(1, Math.min(MAX_CREATIVE_RADIUS, creativeRadius)) : RADIUS;
    }

    public static double costFraction(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case SURVIVAL -> 0.75;
            case HARDCORE -> 0.90;
        };
    }

    public static long cooldownTicks(Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case SURVIVAL -> 5 * 60 * 20;
            case HARDCORE -> 10 * 60 * 20;
        };
    }

    public enum Check { OK, NOT_HONORED, COOLDOWN, NO_ENERGY }

    /** Can a charge start? (Energy is checked now and again on release.) */
    public static Check check(ProgressionData d, Mode mode, long now, double max, boolean honoredActive) {
        if (!honoredActive) return Check.NOT_HONORED;
        if (mode == Mode.CREATIVE) return Check.OK;
        Long ready = d.cooldowns.get(ID);
        if (ready != null && ready > now) return Check.COOLDOWN;
        if (d.energy + 1e-9 < max * costFraction(mode)) return Check.NO_ENERGY;
        return Check.OK;
    }

    /** Pays on release. Returns false (and pays nothing) if the energy is no longer there. */
    public static boolean commit(ProgressionData d, Mode mode, long now, double max) {
        if (mode == Mode.CREATIVE) return true;
        double cost = max * costFraction(mode);
        if (d.energy + 1e-9 < cost) return false;
        d.energy = Math.max(0, d.energy - cost);
        d.cooldowns.put(ID, now + cooldownTicks(mode));
        return true;
    }

    /** Damage at a distance from the centre: lethal core, falling off to 10% at the edge. */
    public static double damageAt(double distance, int radius) {
        if (distance > radius) return 0;
        double f = 1 - distance / radius;
        return 20 + 380 * f * f;
    }
}
