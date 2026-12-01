package com.jjkmod.core.tutorial;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Per-profile onboarding state, persisted as JSON (versioned schema). Stages run in order; ordinary
 * tutorials can be skipped and replayed any time (spec section 2.1).
 *
 * <p>Training is non-rewarding by design: nothing here grants progression, so replaying cannot be farmed.
 */
public final class OnboardingProgress {
    public static final int SCHEMA_VERSION = 1;

    public enum Status { NOT_STARTED, IN_PROGRESS, COMPLETED, SKIPPED }

    public int schemaVersion = SCHEMA_VERSION;
    /** Whether the first-world onboarding offer has been shown (accepted, skipped or postponed). */
    public boolean offered = false;
    public Map<TutorialStage, Status> stages = new EnumMap<>(TutorialStage.class);
    /** Innates whose tailored tutorial has been offered (accepted or skipped). Replay any time from Abilities. */
    public java.util.Set<String> innateTutorialsOffered = new java.util.LinkedHashSet<>();

    public OnboardingProgress() {
        sanitize();
    }

    public Status status(TutorialStage s) {
        return stages.getOrDefault(s, Status.NOT_STARTED);
    }

    /** Next implemented stage that is neither completed nor skipped. */
    public Optional<TutorialStage> next() {
        for (TutorialStage s : TutorialStage.values()) {
            if (!s.implemented()) continue;
            Status st = status(s);
            if (st != Status.COMPLETED && st != Status.SKIPPED) return Optional.of(s);
        }
        return Optional.empty();
    }

    /** Every implemented stage has been completed or skipped. */
    public boolean isFinished() {
        return next().isEmpty();
    }

    public void start(TutorialStage s) {
        requireImplemented(s);
        stages.put(s, Status.IN_PROGRESS);
    }

    public void complete(TutorialStage s) {
        requireImplemented(s);
        stages.put(s, Status.COMPLETED);
    }

    /** Skips one stage. */
    public void skip(TutorialStage s) {
        requireImplemented(s);
        if (status(s) != Status.COMPLETED) stages.put(s, Status.SKIPPED);
    }

    /** Skips the whole onboarding. Completed stages stay completed. */
    public void skipAll() {
        offered = true;
        for (TutorialStage s : TutorialStage.values()) {
            if (s.implemented()) skip(s);
        }
    }

    /** Replays one stage: it becomes in-progress again; completion history is not needed for anything else. */
    public void replay(TutorialStage s) {
        start(s);
    }

    /** Replays the entire onboarding from the first stage. */
    public void replayAll() {
        for (TutorialStage s : TutorialStage.values()) stages.put(s, Status.NOT_STARTED);
        offered = true;
    }

    public OnboardingProgress sanitize() {
        if (stages == null) stages = new EnumMap<>(TutorialStage.class);
        if (innateTutorialsOffered == null) innateTutorialsOffered = new java.util.LinkedHashSet<>();
        stages.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        for (TutorialStage s : TutorialStage.values()) stages.putIfAbsent(s, Status.NOT_STARTED);
        // An in-progress stage from a previous session resumes from its start.
        stages.replaceAll((k, v) -> v == Status.IN_PROGRESS ? Status.NOT_STARTED : v);
        schemaVersion = SCHEMA_VERSION;
        return this;
    }

    private static void requireImplemented(TutorialStage s) {
        if (!s.implemented()) throw new IllegalArgumentException("Tutorial stage " + s + " is not implemented yet");
    }
}
