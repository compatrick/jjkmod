package com.jjkmod.core.spin;

import com.jjkmod.core.innate.Grade;

import java.util.EnumMap;
import java.util.Map;

/**
 * Spinner tuning (spec section 3). All values are proposed defaults and configurable.
 *
 * <p>Pity: spins counted since the last Special Grade. Spin numbers 1..{@link #softPityStart} use the base Special
 * chance; after that the chance rises linearly so that spin {@link #hardPity} is a guaranteed Special Grade.
 */
public final class SpinConfig {
    public final Map<Grade, Double> tierWeights = new EnumMap<>(Grade.class);
    /** Last spin number (since the previous Special) that uses the base chance. */
    public int softPityStart = 50;
    /** Spin number that guarantees a Special Grade. */
    public int hardPity = 100;
    /** Chance that a hard-pity Special is the selected target (rest is spread over the other Specials). */
    public double targetWeight = 0.60;

    public SpinConfig() {
        for (Grade g : Grade.values()) {
            if (g.spinnable()) tierWeights.put(g, (double) g.spinWeight());
        }
    }

    public static SpinConfig defaults() {
        return new SpinConfig();
    }

    public double totalWeight() {
        return tierWeights.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public void validate() {
        if (!tierWeights.containsKey(Grade.SPECIAL)) throw new IllegalStateException("Special tier weight missing");
        for (var e : tierWeights.entrySet()) {
            if (!e.getKey().spinnable()) throw new IllegalStateException(e.getKey() + " is not spinnable");
            if (e.getValue() < 0) throw new IllegalStateException("Negative weight for " + e.getKey());
        }
        if (softPityStart < 0 || hardPity <= softPityStart) throw new IllegalStateException("Need 0 <= softPityStart < hardPity");
        if (targetWeight < 0 || targetWeight > 1) throw new IllegalStateException("targetWeight must be in [0,1]");
    }
}
