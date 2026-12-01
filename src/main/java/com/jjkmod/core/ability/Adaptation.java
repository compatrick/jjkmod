package com.jjkmod.core.ability;

import com.jjkmod.core.energy.CursedEnergy;

import java.util.HashMap;
import java.util.Map;

/**
 * Divine Adaptation (spec 6): repeated attacks of the same kind gradually grant resistance to that kind, never
 * unlimited invulnerability outside Creative. Each hit adds {@link #STEP} (times the form multiplier); resistance to a
 * kind resets if it isn't hit for {@link #DECAY_TICKS}. Caps per mode are proposed (D-042).
 */
public final class Adaptation {
    public static final double STEP = 0.10;
    public static final long DECAY_TICKS = 600; // 30 s

    public static double cap(CursedEnergy.Mode mode) {
        return switch (mode) {
            case SURVIVAL -> 0.60;
            case HARDCORE -> 0.40;
            case CREATIVE -> 1.00;
        };
    }

    private final Map<String, Double> resistance = new HashMap<>();
    private final Map<String, Long> lastHit = new HashMap<>();

    /**
     * Records a hit of {@code kind} and returns the damage reduction (0..cap) that applies to THIS hit, i.e. what
     * was learned from earlier hits.
     */
    public double onHit(String kind, long now, CursedEnergy.Mode mode, double multiplier) {
        Long last = lastHit.get(kind);
        if (last != null && now - last > DECAY_TICKS) resistance.remove(kind);
        double current = resistance.getOrDefault(kind, 0.0);
        double cap = cap(mode);
        resistance.put(kind, Math.min(cap, current + STEP * Math.max(0, multiplier)));
        lastHit.put(kind, now);
        return Math.min(cap, current);
    }

    public double resistance(String kind) {
        return resistance.getOrDefault(kind, 0.0);
    }

    public void reset() {
        resistance.clear();
        lastHit.clear();
    }
}
