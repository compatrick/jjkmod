package com.jjkmod.core.training;

/**
 * Progress of one private training session (spec 12 and 2.1). Pure logic: the server feeds events, this decides
 * progress. Failing restarts the exercise; nothing here grants rewards (see TechniqueService.completeTraining).
 */
public final class TrainingSession {
    public enum Kind {
        /** Scroll training or Hand Sign Guide practice for one universal technique. */
        TECHNIQUE,
        /** Onboarding stage 6: aiming/attacking/defending/timing against harmless dummies. */
        COMBAT,
        /** Tailored tutorial for a newly unlocked/equipped innate: try every one of its abilities (spec 2.1). */
        INNATE
    }

    public enum Phase { PRACTICE, OBJECTIVE, COMPLETE }

    /** Combat drill targets (onboarding stage 6). */
    public static final int COMBAT_HITS = 3, COMBAT_TIMED = 3, COMBAT_DEFENDS = 2;

    private final Kind kind;
    private final String technique;
    private final boolean preview;
    private final int practiceNeeded;
    private final String objective;

    private Phase phase;
    private int practiceDone;
    private int hits, timedHits, defends;
    private int failures;

    private TrainingSession(Kind kind, String technique, boolean preview, int practiceNeeded, String objective) {
        this.kind = kind;
        this.technique = technique;
        this.preview = preview;
        this.practiceNeeded = Math.max(0, practiceNeeded);
        this.objective = objective;
        restart();
    }

    public static TrainingSession technique(String techniqueId, int practice, String objective, boolean preview) {
        return new TrainingSession(Kind.TECHNIQUE, techniqueId, preview, practice, objective);
    }

    public static TrainingSession combat() {
        return new TrainingSession(Kind.COMBAT, null, true, 0, "combat");
    }

    private final java.util.LinkedHashSet<String> abilitiesLeft = new java.util.LinkedHashSet<>();
    private int abilitiesTotal;

    /** Innate tutorial: complete once every listed ability has been performed (grants nothing). */
    public static TrainingSession innate(String innateId, java.util.List<String> abilityIds) {
        TrainingSession s = new TrainingSession(Kind.INNATE, innateId, true, 0, "innate");
        s.abilitiesLeft.addAll(abilityIds);
        s.abilitiesTotal = abilityIds.size();
        if (abilityIds.isEmpty()) s.phase = Phase.COMPLETE;
        return s;
    }

    public int abilitiesDone() { return abilitiesTotal - abilitiesLeft.size(); }
    public int abilitiesTotal() { return abilitiesTotal; }
    public java.util.Set<String> abilitiesLeft() { return java.util.Collections.unmodifiableSet(abilitiesLeft); }

    /** An innate ability was performed during an innate tutorial. */
    public void onAbility(String abilityId) {
        if (kind != Kind.INNATE || phase == Phase.COMPLETE) return;
        abilitiesLeft.remove(abilityId);
        if (abilitiesLeft.isEmpty()) phase = Phase.COMPLETE;
    }

    public Kind kind() { return kind; }
    public String technique() { return technique; }
    /** Previews and combat practice never grant anything. */
    public boolean preview() { return preview; }
    public String objective() { return objective; }
    public Phase phase() { return phase; }
    public int practiceDone() { return practiceDone; }
    public int practiceNeeded() { return practiceNeeded; }
    public int failures() { return failures; }
    public int hits() { return hits; }
    public int timedHits() { return timedHits; }
    public int defends() { return defends; }
    public boolean complete() { return phase == Phase.COMPLETE; }

    /** A successful practice cast of the session's technique. */
    public void onCast(String techniqueId) {
        if (kind != Kind.TECHNIQUE || !techniqueId.equals(technique)) return;
        if (phase == Phase.PRACTICE) {
            practiceDone++;
            if (practiceDone >= practiceNeeded) phase = Phase.OBJECTIVE;
            return; // a practice cast never doubles as the objective
        }
        // "cast" objectives: one more clean cast after practice completes the exercise.
        if (phase == Phase.OBJECTIVE && "cast".equals(objective)) phase = Phase.COMPLETE;
    }

    /** The simulation objective was met (healed to full, blocked the shrine, landed Black Flash, found the curse). */
    public void objectiveMet() {
        if (kind == Kind.TECHNIQUE && phase == Phase.OBJECTIVE) phase = Phase.COMPLETE;
    }

    /** Failure restarts the exercise from the beginning (spec 12). No penalty beyond that. */
    public void fail() {
        if (phase == Phase.COMPLETE) return;
        failures++;
        restart();
    }

    // ---- combat drill
    public void onDummyHit(boolean fullyCharged) {
        if (kind != Kind.COMBAT || phase == Phase.COMPLETE) return;
        hits++;
        if (fullyCharged) timedHits++;
        checkCombat();
    }

    public void onDefended() {
        if (kind != Kind.COMBAT || phase == Phase.COMPLETE) return;
        defends++;
        checkCombat();
    }

    private void checkCombat() {
        if (hits >= COMBAT_HITS && timedHits >= COMBAT_TIMED && defends >= COMBAT_DEFENDS) phase = Phase.COMPLETE;
    }

    private void restart() {
        practiceDone = 0;
        hits = timedHits = defends = 0;
        phase = (kind == Kind.COMBAT || practiceNeeded == 0) ? Phase.OBJECTIVE : Phase.PRACTICE;
    }
}
