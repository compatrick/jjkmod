package com.jjkmod.core.technique;

import com.jjkmod.core.energy.CursedEnergy;

/**
 * A universal technique definition (spec section 12). Values per mode; Creative always has no cost or cooldown.
 *
 * @param gesture   gesture registry id ("" if none yet)
 * @param power     technique-specific magnitude (heal HP, radius, damage multiplier, ...)
 * @param practice  successful casts required in training before the objective
 * @param objective training simulation id
 */
public record Technique(String id, String name, String gesture, Status status,
                        double costSurvival, double costHardcore,
                        double cooldownSurvival, double cooldownHardcore,
                        double durationSurvival, double durationHardcore,
                        double power, String description, int practice, String objective) {

    public enum Status {
        AVAILABLE,
        /** Spec: "implement only after agreement" (Domain Amplification). Listed, never castable or learnable. */
        PENDING_RULES
    }

    public boolean available() { return status == Status.AVAILABLE; }

    public double cost(CursedEnergy.Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case HARDCORE -> costHardcore;
            case SURVIVAL -> costSurvival;
        };
    }

    /** Cooldown in ticks. */
    public long cooldownTicks(CursedEnergy.Mode mode) {
        return switch (mode) {
            case CREATIVE -> 0;
            case HARDCORE -> Math.round(cooldownHardcore * 20);
            case SURVIVAL -> Math.round(cooldownSurvival * 20);
        };
    }

    /** Duration in ticks; Creative uses the Survival duration (0 = instant). */
    public long durationTicks(CursedEnergy.Mode mode) {
        return Math.round((mode == CursedEnergy.Mode.HARDCORE ? durationHardcore : durationSurvival) * 20);
    }
}
