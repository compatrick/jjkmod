package com.jjkmod.core.spin;

import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure roll logic: given the current pity count and target, picks a tier and then an innate.
 * Never touches saved data; {@link ProgressionService} applies the result.
 */
public final class Spinner {
    private final InnateRoster roster;
    private final SpinConfig config;

    /**
     * @param spinNumber  1-based spin number since the last Special Grade
     * @param hardPity    this roll was the guaranteed hard-pity spin
     * @param targetBoost the target weighting was applied to choose the innate
     */
    public record Roll(Innate innate, int spinNumber, boolean hardPity, boolean targetBoost) {
        public Grade grade() { return innate.grade(); }
    }

    public Spinner(InnateRoster roster, SpinConfig config) {
        config.validate();
        this.roster = roster;
        this.config = config;
        for (Grade g : config.tierWeights.keySet()) {
            if (config.tierWeights.get(g) > 0 && spinPool(g).isEmpty()) {
                throw new IllegalStateException("Tier " + g + " has weight but no spinnable innates");
            }
        }
    }

    public SpinConfig config() { return config; }

    /** Probability that spin number {@code n} (1-based since the last Special) yields a Special Grade. */
    public double specialChance(int n) {
        double base = config.tierWeights.getOrDefault(Grade.SPECIAL, 0.0) / config.totalWeight();
        if (n >= config.hardPity) return 1.0;
        if (n <= config.softPityStart) return base;
        double t = (double) (n - config.softPityStart) / (config.hardPity - config.softPityStart);
        return base + (1.0 - base) * t;
    }

    /**
     * @param pity   unsuccessful spins since the last Special Grade (0 after a Special)
     * @param target preferred Special Grade innate id, or null
     */
    public Roll roll(int pity, String target, Rng rng) {
        int n = pity + 1;
        double pSpecial = specialChance(n);
        Grade grade;
        double r = rng.nextDouble();
        if (r < pSpecial) {
            grade = Grade.SPECIAL;
        } else {
            // Re-scale the remainder onto the non-Special tiers, keeping their relative weights.
            double u = (r - pSpecial) / (1.0 - pSpecial);
            grade = pickTier(u);
        }

        boolean hard = n >= config.hardPity;
        Innate target0 = roster.get(target).filter(i -> i.grade() == Grade.SPECIAL && i.spinnable()).orElse(null);
        if (grade == Grade.SPECIAL && hard && target0 != null) {
            if (rng.nextDouble() < config.targetWeight) return new Roll(target0, n, true, true);
            List<Innate> others = new ArrayList<>(spinPool(Grade.SPECIAL));
            others.remove(target0);
            if (others.isEmpty()) return new Roll(target0, n, true, true);
            return new Roll(pickWeighted(others, rng.nextDouble()), n, true, true);
        }
        return new Roll(pickWeighted(spinPool(grade), rng.nextDouble()), n, hard, false);
    }

    private Grade pickTier(double u) {
        double total = 0;
        for (var e : config.tierWeights.entrySet()) if (e.getKey() != Grade.SPECIAL) total += e.getValue();
        double acc = 0;
        Grade last = null;
        for (var e : config.tierWeights.entrySet()) {
            if (e.getKey() == Grade.SPECIAL || e.getValue() <= 0) continue;
            acc += e.getValue() / total;
            last = e.getKey();
            if (u < acc) return e.getKey();
        }
        return last; // floating-point edge (u ~ 1)
    }

    private List<Innate> spinPool(Grade g) {
        return roster.ofGrade(g).stream().filter(Innate::spinnable).toList();
    }

    private static Innate pickWeighted(List<Innate> pool, double u) {
        double total = pool.stream().mapToDouble(Innate::weight).sum();
        double acc = 0;
        for (Innate i : pool) {
            acc += i.weight() / total;
            if (u < acc) return i;
        }
        return pool.get(pool.size() - 1);
    }
}
