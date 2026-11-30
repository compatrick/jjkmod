package com.jjkmod.core.training;

import com.jjkmod.core.technique.BlackFlashWindow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrainingTest {
    static final String RCT = "jjkmod:reverse_cursed_technique";

    @Test
    void practiceThenObjective() {
        TrainingSession s = TrainingSession.technique(RCT, 2, "heal_to_full", false);
        assertEquals(TrainingSession.Phase.PRACTICE, s.phase());
        s.objectiveMet();
        assertEquals(TrainingSession.Phase.PRACTICE, s.phase(), "objective can't be skipped");
        s.onCast("jjkmod:other");
        assertEquals(0, s.practiceDone(), "other techniques don't count");
        s.onCast(RCT);
        s.onCast(RCT);
        assertEquals(TrainingSession.Phase.OBJECTIVE, s.phase());
        s.objectiveMet();
        assertTrue(s.complete());
    }

    @Test
    void castObjectiveNeedsOneMoreCastAfterPractice() {
        TrainingSession s = TrainingSession.technique("jjkmod:basic_barrier", 2, "cast", false);
        s.onCast("jjkmod:basic_barrier");
        s.onCast("jjkmod:basic_barrier");
        assertFalse(s.complete(), "the last practice cast doesn't double as the objective");
        s.onCast("jjkmod:basic_barrier");
        assertTrue(s.complete());
    }

    @Test
    void zeroPracticeStartsAtObjective() {
        TrainingSession s = TrainingSession.technique("x:y", 0, "cast", true);
        assertEquals(TrainingSession.Phase.OBJECTIVE, s.phase());
        s.onCast("x:y");
        assertTrue(s.complete());
        assertTrue(s.preview());
    }

    @Test
    void failureRestartsTheWholeExercise() {
        TrainingSession s = TrainingSession.technique("jjkmod:simple_domain", 1, "survive_shrine", false);
        s.onCast("jjkmod:simple_domain");
        assertEquals(TrainingSession.Phase.OBJECTIVE, s.phase());
        s.fail();
        assertEquals(TrainingSession.Phase.PRACTICE, s.phase());
        assertEquals(0, s.practiceDone());
        assertEquals(1, s.failures());
        s.onCast("jjkmod:simple_domain");
        s.objectiveMet();
        assertTrue(s.complete());
        s.fail();
        assertTrue(s.complete(), "completion is final");
    }

    @Test
    void combatDrillNeedsHitsTimingAndDefence() {
        TrainingSession s = TrainingSession.combat();
        assertTrue(s.preview(), "combat practice never grants anything");
        for (int i = 0; i < 5; i++) s.onDummyHit(false);
        assertFalse(s.complete(), "spamming weak hits is not enough");
        for (int i = 0; i < TrainingSession.COMBAT_TIMED; i++) s.onDummyHit(true);
        assertFalse(s.complete());
        s.onDefended();
        s.onDefended();
        assertTrue(s.complete());
    }

    @Test
    void blackFlashTimingWindow() {
        BlackFlashWindow w = new BlackFlashWindow();
        assertEquals(BlackFlashWindow.Result.NOT_PRIMED, w.strike(0));
        w.prime(100);
        assertEquals(BlackFlashWindow.Result.TOO_EARLY, w.strike(100 + BlackFlashWindow.WINDOW_START - 1));
        assertEquals(BlackFlashWindow.Result.NOT_PRIMED, w.strike(110), "prime is consumed by any strike");
        w.prime(200);
        assertEquals(BlackFlashWindow.Result.BLACK_FLASH, w.strike(200 + BlackFlashWindow.WINDOW_START));
        w.prime(300);
        assertEquals(BlackFlashWindow.Result.BLACK_FLASH, w.strike(300 + BlackFlashWindow.WINDOW_END));
        w.prime(400);
        assertEquals(BlackFlashWindow.Result.TOO_LATE, w.strike(400 + BlackFlashWindow.WINDOW_END + 1));
        w.prime(500);
        assertTrue(w.primed(510));
        assertEquals(10, w.elapsed(510));
        assertFalse(w.primed(500 + BlackFlashWindow.WINDOW_END + 1));
        assertEquals(-1, w.elapsed(600));
    }

    @Test
    void shrineDrillTelegraphsThenStrikes() {
        ShrineDrill drill = new ShrineDrill(0);
        int warnings = 0;
        ShrineDrill.Event last = ShrineDrill.Event.NONE;
        long t;
        for (t = 1; t <= ShrineDrill.CALM_TICKS + ShrineDrill.WARNING_TICKS; t++) {
            ShrineDrill.Event e = drill.tick(t, false);
            if (e == ShrineDrill.Event.WARNING) warnings++;
            if (e != ShrineDrill.Event.NONE) last = e;
        }
        assertEquals(1, warnings, "always warned before the slash");
        assertEquals(ShrineDrill.Event.HIT, last);
        // Next cycle with Simple Domain up: blocked.
        ShrineDrill.Event e = ShrineDrill.Event.NONE;
        for (long u = t; u <= t + ShrineDrill.CALM_TICKS + ShrineDrill.WARNING_TICKS; u++) {
            ShrineDrill.Event ev = drill.tick(u, true);
            if (ev == ShrineDrill.Event.BLOCKED || ev == ShrineDrill.Event.HIT) e = ev;
        }
        assertEquals(ShrineDrill.Event.BLOCKED, e);
    }

    @Test
    void returnSnapshotRoundTrip() {
        ReturnSnapshot s = new ReturnSnapshot();
        s.dimension = "minecraft:overworld";
        s.x = 1.5; s.y = 64; s.z = -3.25;
        s.health = 7.5f;
        s.food = 12;
        s.effects.add(new ReturnSnapshot.Effect("minecraft:speed", 200, 1, false, true));
        ReturnSnapshot back = ReturnSnapshot.fromJson(s.toJson());
        assertNotNull(back);
        assertEquals("minecraft:overworld", back.dimension);
        assertEquals(7.5f, back.health);
        assertEquals(1, back.effects.size());
        assertEquals("minecraft:speed", back.effects.get(0).id);
        assertNull(ReturnSnapshot.fromJson(""));
        assertNull(ReturnSnapshot.fromJson("{garbage"));
        assertNull(ReturnSnapshot.fromJson("{}"), "no dimension: unusable");
    }
}
