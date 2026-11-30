package com.jjkmod.core.gesture;

import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static com.jjkmod.core.Poses.HEAD;
import static org.junit.jupiter.api.Assertions.*;

/** The guide's live feedback must agree exactly with what the recognizer accepts. */
class LiveFeedbackTest {
    private final CalibrationProfile profile = new CalibrationProfile();

    private static HandFrame randomHand(SplittableRandom r) {
        HandFrame.Builder b = HandFrame.builder()
                .tracked(r.nextDouble() > 0.05)
                .confidence(r.nextDouble())
                .position(new Vec3d(r.nextDouble(-0.4, 0.4), r.nextDouble(0.6, 1.8), r.nextDouble(-0.2, 0.7)))
                .palmNormal(new Vec3d(r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 1)))
                .velocity(new Vec3d(r.nextDouble(-1.5, 1.5), r.nextDouble(-1.5, 1.5), r.nextDouble(-1.5, 1.5)));
        // Bias curls/pinches toward clear values so matches actually occur.
        for (Finger f : Finger.values()) b.curl(f, r.nextBoolean() ? r.nextDouble(0, 0.3) : r.nextDouble(0.7, 1));
        for (Finger f : Finger.PINCHABLE) b.pinch(f, r.nextDouble() < 0.8 ? r.nextDouble(0, 0.3) : r.nextDouble(0.85, 1));
        return b.build();
    }

    @Test
    void allChecksPassIffConstraintMatches() {
        SplittableRandom r = new SplittableRandom(4242);
        int matched = 0;
        for (GestureDefinition g : GestureRegistry.loadDefault().all()) {
            for (HandConstraint c : new HandConstraint[]{g.main(), g.off(), g.either()}) {
                if (c == null) continue;
                for (int i = 0; i < 4000; i++) {
                    HandFrame h = randomHand(r);
                    boolean matches = c.matches(h, HEAD, 0, profile);
                    boolean allOk = c.explain(h, HEAD, 0, profile).stream().allMatch(HandConstraint.Check::ok);
                    assertEquals(matches, allOk, g.id() + " disagrees for " + h);
                    if (matches) matched++;
                }
            }
        }
        assertTrue(matched > 50, "sampling should hit real matches, got " + matched);
    }

    @Test
    void describeListsEveryConstrainedFinger() {
        GestureDefinition rct = GestureRegistry.loadDefault().get("jjkmod:rct").orElseThrow();
        var lines = rct.main().describe();
        assertTrue(lines.contains("Index: extended"));
        assertTrue(lines.contains("Ring: curled"));
        assertTrue(lines.contains("Position: near your chest"));
        assertFalse(lines.stream().anyMatch(l -> l.startsWith("Thumb:")), "unconstrained fingers are not listed");
    }

    @Test
    void untrackedHandFailsEveryCheck() {
        GestureDefinition jump = GestureRegistry.loadDefault().get("jjkmod:jump").orElseThrow();
        var checks = jump.main().explain(HandFrame.UNTRACKED, HEAD, 0, profile);
        assertTrue(checks.stream().noneMatch(HandConstraint.Check::ok));
        assertEquals("Hand tracked", checks.get(0).requirement());
    }
}
