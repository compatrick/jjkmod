package com.jjkmod.core.tutorial;

import com.google.gson.Gson;
import com.jjkmod.core.input.InputMode;
import com.jjkmod.core.locomotion.MoveIntent;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class TutorialTest {

    @Test
    void stagesAreInConfirmedOrder() {
        assertEquals(Arrays.asList(TutorialStage.CALIBRATION, TutorialStage.MOVEMENT, TutorialStage.EMERGENCY_CONTROLS,
                TutorialStage.CURSED_ENERGY, TutorialStage.HAND_SIGNS, TutorialStage.COMBAT, TutorialStage.FLIGHT),
                Arrays.asList(TutorialStage.values()));
    }

    @Test
    void onboardingProgressesThroughImplementedStages() {
        OnboardingProgress p = new OnboardingProgress();
        assertEquals(TutorialStage.CALIBRATION, p.next().orElseThrow());
        p.start(TutorialStage.CALIBRATION);
        assertEquals(OnboardingProgress.Status.IN_PROGRESS, p.status(TutorialStage.CALIBRATION));
        p.complete(TutorialStage.CALIBRATION);
        assertEquals(TutorialStage.MOVEMENT, p.next().orElseThrow());
        p.complete(TutorialStage.MOVEMENT);
        assertEquals(TutorialStage.EMERGENCY_CONTROLS, p.next().orElseThrow(), "stages run in the confirmed order");
        p.complete(TutorialStage.EMERGENCY_CONTROLS);
        p.complete(TutorialStage.CURSED_ENERGY);
        p.complete(TutorialStage.HAND_SIGNS);
        assertEquals(TutorialStage.COMBAT, p.next().orElseThrow());
        p.complete(TutorialStage.COMBAT);
        assertTrue(p.isFinished(), "unimplemented stages (Flight) must not block completion");
    }

    @Test
    void skipAndReplay() {
        OnboardingProgress p = new OnboardingProgress();
        p.complete(TutorialStage.CALIBRATION);
        p.skipAll();
        assertTrue(p.isFinished());
        assertTrue(p.offered);
        assertEquals(OnboardingProgress.Status.COMPLETED, p.status(TutorialStage.CALIBRATION), "skip keeps completions");
        assertEquals(OnboardingProgress.Status.SKIPPED, p.status(TutorialStage.MOVEMENT));

        p.replay(TutorialStage.MOVEMENT);
        assertEquals(OnboardingProgress.Status.IN_PROGRESS, p.status(TutorialStage.MOVEMENT));
        p.replayAll();
        assertEquals(TutorialStage.CALIBRATION, p.next().orElseThrow());
    }

    @Test
    void unimplementedStagesCannotBeStarted() {
        OnboardingProgress p = new OnboardingProgress();
        assertThrows(IllegalArgumentException.class, () -> p.start(TutorialStage.FLIGHT));
    }

    @Test
    void persistsAsVersionedJsonAndResumesInterruptedStage() {
        OnboardingProgress p = new OnboardingProgress();
        p.offered = true;
        p.complete(TutorialStage.CALIBRATION);
        p.start(TutorialStage.MOVEMENT);
        Gson gson = new Gson();
        String json = gson.toJson(p);
        assertTrue(json.contains("\"schemaVersion\":1"));
        OnboardingProgress back = gson.fromJson(json, OnboardingProgress.class).sanitize();
        assertTrue(back.offered);
        assertEquals(OnboardingProgress.Status.COMPLETED, back.status(TutorialStage.CALIBRATION));
        assertEquals(OnboardingProgress.Status.NOT_STARTED, back.status(TutorialStage.MOVEMENT));
        assertEquals(TutorialStage.MOVEMENT, back.next().orElseThrow());
    }

    @Test
    void sanitizeHandlesCorruptOrEmptyFile() {
        OnboardingProgress p = new Gson().fromJson("{\"stages\":null}", OnboardingProgress.class).sanitize();
        assertEquals(TutorialStage.CALIBRATION, p.next().orElseThrow());
        OnboardingProgress q = new Gson().fromJson("{\"stages\":{\"BOGUS\":\"COMPLETED\"}}", OnboardingProgress.class).sanitize();
        assertEquals(TutorialStage.CALIBRATION, q.next().orElseThrow());
    }

    // ------------------------------------------------------------------ movement stage

    private static MoveIntent move(double fwd, boolean sprint) {
        return new MoveIntent(fwd, 0, sprint, false, false, 0);
    }

    @Test
    void movementTasksCompleteFromRealMovement() {
        MovementTutorial t = new MovementTutorial();
        assertEquals(MovementTutorial.Task.WALK, t.current().orElseThrow());
        for (int i = 0; i < 30; i++) t.tick(move(1, false), 0.11, 0);
        assertTrue(t.isDone(MovementTutorial.Task.WALK));
        for (int i = 0; i < MovementTutorial.SPRINT_TICKS; i++) t.tick(move(1, true), 0.28, 0);
        assertTrue(t.isDone(MovementTutorial.Task.SPRINT));
        t.tick(new MoveIntent(0, 0, false, true, false, 0), 0, 0);
        t.tick(new MoveIntent(0, 0, false, false, true, 0), 0, 0);
        for (int i = 0; i < MovementTutorial.STOP_TICKS; i++) t.tick(MoveIntent.NONE, 0, 0);
        assertTrue(t.isDone(MovementTutorial.Task.STOP));
        assertFalse(t.isComplete());
        t.tick(MoveIntent.NONE, 0, 45);
        assertTrue(t.isComplete());
        assertTrue(t.current().isEmpty());
    }

    @Test
    void stopRequiresHavingMovedFirst() {
        MovementTutorial t = new MovementTutorial();
        for (int i = 0; i < 100; i++) t.tick(MoveIntent.NONE, 0, 0);
        assertFalse(t.isDone(MovementTutorial.Task.STOP));
    }

    @Test
    void walkingIntoAWallDoesNotCount() {
        MovementTutorial t = new MovementTutorial();
        for (int i = 0; i < 100; i++) t.tick(move(1, true), 0, 0);
        assertFalse(t.isDone(MovementTutorial.Task.WALK));
        assertFalse(t.isDone(MovementTutorial.Task.SPRINT));
    }

    @Test
    void everyTaskHasInstructionsForEveryInputMode() {
        for (InputMode mode : InputMode.values()) {
            for (MovementTutorial.Task task : MovementTutorial.Task.values()) {
                assertFalse(MovementTutorial.instruction(task, mode).isBlank(), task + "/" + mode);
            }
        }
    }
}
