package com.jjkmod.core.technique;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;

/**
 * Server-side validation and bookkeeping for universal techniques. Identical for every input route
 * (gesture, controller menu, keyboard), per spec section 2.
 */
public final class TechniqueService {
    /** Permanent capacity granted the first time each technique is legitimately learned (spec 13: first training +250). */
    public static final double FIRST_TRAINING_REWARD = 250;

    private final TechniqueRoster roster;

    public TechniqueService(TechniqueRoster roster) {
        this.roster = roster;
    }

    public TechniqueRoster roster() { return roster; }

    public enum CastCheck { OK, UNKNOWN, UNAVAILABLE, NOT_LEARNED, COOLDOWN, NO_ENERGY, RESTRICTED, FORM_BLOCKS }

    /** Creative is a testing sandbox: every available technique is usable there. */
    public boolean canUse(ProgressionData d, String id, boolean creative) {
        return creative || d.learned.contains(id);
    }

    /**
     * @param practice inside a training session: unlimited energy, no cooldowns, learned not required (previews)
     * @param now      server game tick
     * @param max      current max energy
     */
    public CastCheck check(ProgressionData d, String id, CursedEnergy.Mode mode, boolean practice, long now, double max) {
        Technique t = roster.get(id).orElse(null);
        if (t == null) return CastCheck.UNKNOWN;
        if (!t.available()) return CastCheck.UNAVAILABLE;
        // Heavenly Restriction (zero cursed energy) and Fox form block techniques (spec 8, 14).
        var block = com.jjkmod.core.ability.AbilityService.globalBlockStatic(d, mode == CursedEnergy.Mode.CREATIVE);
        if (block == com.jjkmod.core.ability.AbilityService.Check.RESTRICTED) return CastCheck.RESTRICTED;
        if (block == com.jjkmod.core.ability.AbilityService.Check.FORM_BLOCKS) return CastCheck.FORM_BLOCKS;
        if (practice) return CastCheck.OK;
        if (!canUse(d, id, mode == CursedEnergy.Mode.CREATIVE)) return CastCheck.NOT_LEARNED;
        if (mode == CursedEnergy.Mode.CREATIVE) return CastCheck.OK;
        if (cooldownRemaining(d, id, now) > 0) return CastCheck.COOLDOWN;
        if (d.energy + 1e-9 < t.cost(mode)) return CastCheck.NO_ENERGY;
        return CastCheck.OK;
    }

    /** Pays the cost and starts the cooldown. Call only after {@link #check} returned OK. No-op in practice/Creative. */
    public void commit(ProgressionData d, String id, CursedEnergy.Mode mode, boolean practice, long now, double max) {
        if (practice || mode == CursedEnergy.Mode.CREATIVE) return;
        Technique t = roster.get(id).orElseThrow();
        if (!CursedEnergy.trySpend(d, t.cost(mode), max, mode)) throw new IllegalStateException("commit without energy");
        long cd = t.cooldownTicks(mode);
        if (cd > 0) d.cooldowns.put(id, now + cd);
    }

    public long cooldownRemaining(ProgressionData d, String id, long now) {
        Long ready = d.cooldowns.get(id);
        return ready == null ? 0 : Math.max(0, ready - now);
    }

    // ------------------------------------------------------------------ learning

    public enum LearnResult {
        /** First legitimate learning: technique saved and one-time capacity reward granted. */
        LEARNED,
        /** Already known: repeat practice, no reward (no farming). */
        ALREADY_KNOWN,
        /** Preview of a locked technique (e.g. from the Hand Sign Guide): grants nothing. */
        PREVIEW_ONLY,
        /** Completed in Creative: recorded as test-only. */
        CREATIVE_ONLY,
        /** The scroll was no longer in the inventory at completion. */
        MISSING_SCROLL,
        UNAVAILABLE
    }

    /**
     * Called when a training simulation is completed. Only a legitimate (non-preview, non-Creative) completion with the
     * scroll still held teaches the technique; the capacity reward is granted at most once per technique ever.
     */
    public LearnResult completeTraining(ProgressionData d, String id, boolean creative, boolean preview, boolean hasScroll) {
        Technique t = roster.get(id).orElse(null);
        if (t == null || !t.available()) return LearnResult.UNAVAILABLE;
        if (preview) return LearnResult.PREVIEW_ONLY;
        if (creative) {
            if (!d.learned.contains(id)) d.creativeLearned.add(id);
            return d.learned.contains(id) ? LearnResult.ALREADY_KNOWN : LearnResult.CREATIVE_ONLY;
        }
        if (d.learned.contains(id)) return LearnResult.ALREADY_KNOWN;
        if (!hasScroll) return LearnResult.MISSING_SCROLL;
        d.learned.add(id);
        if (d.trainingRewarded.add(id)) CursedEnergy.addEarnedCapacity(d, FIRST_TRAINING_REWARD);
        return LearnResult.LEARNED;
    }

    /** All available techniques learned legitimately (part of the God of Jujutsu requirements, Phase 7). */
    public boolean allLearned(ProgressionData d) {
        return roster.godChecklist().stream().allMatch(d.learned::contains);
    }
}
