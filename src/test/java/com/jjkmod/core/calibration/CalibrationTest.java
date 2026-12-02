package com.jjkmod.core.calibration;

import com.google.gson.Gson;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.jjkmod.core.calibration.CalibrationSession.Step.*;
import static org.junit.jupiter.api.Assertions.*;

class CalibrationTest {
    static final InputCapabilities FULL = new InputCapabilities(true, true, true, true);
    static final InputCapabilities CONTROLLERS = new InputCapabilities(true, false, true, true);

    private static InputFrame frame(Vec3d head, HandFrame l, HandFrame r) {
        return new InputFrame(0, head, 0, l, r);
    }

    private static HandFrame hand(Vec3d pos, double curl) {
        return HandFrame.builder().position(pos).allCurls(curl).build();
    }

    @Test
    void desktopFlowSkipsHardwareSteps() {
        CalibrationSession s = new CalibrationSession(InputCapabilities.DESKTOP, new CalibrationProfile());
        assertEquals(List.of(DONE), s.steps(), "no click-to-choose steps (handedness is a setting, posture is detected)");
        s.chooseHandedness(HandSide.LEFT);
        s.choosePosture(true);
        assertTrue(s.isDone());
        CalibrationProfile p = s.result();
        assertEquals(HandSide.LEFT, p.dominantHand);
        assertTrue(p.seated);
        assertTrue(p.calibrated);
    }

    @Test
    void controllerFlowMeasuresBodyButNotFingers() {
        CalibrationSession s = new CalibrationSession(CONTROLLERS, new CalibrationProfile());
        assertEquals(List.of(BODY_HEIGHT, REACH, DONE), s.steps());
    }

    @Test
    void fullFlowMeasuresHeightReachAndFingerRange() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        Vec3d head = new Vec3d(0, 1.75, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) {
            assertEquals(BODY_HEIGHT, s.step());
            s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        }
        assertEquals(REACH, s.step());

        // Hand not yet forward: no progress.
        s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(-0.2, 1.2, 0.1), 0.5)));
        assertEquals(0, s.stepProgress());
        for (int i = 0; i <= CalibrationSession.REACH_TICKS; i++) { // the first tick in position is still "arriving"
            s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(-0.1, 1.5, 0.7), 0.5)));
        }
        assertEquals(OPEN_HANDS, s.step());

        for (int i = 0; i < CalibrationSession.SETTLE_TICKS + CalibrationSession.HAND_TICKS; i++) {
            s.feed(frame(head, hand(Vec3d.ZERO, 0.2), hand(Vec3d.ZERO, 0.3)));
        }
        assertEquals(FISTS, s.step());
        for (int i = 0; i < CalibrationSession.SETTLE_TICKS + CalibrationSession.HAND_TICKS; i++) {
            s.feed(frame(head, hand(Vec3d.ZERO, 0.9), hand(Vec3d.ZERO, 0.8)));
        }
        assertTrue(s.isDone());

        CalibrationProfile p = s.result();
        assertEquals(1.75, p.eyeHeight, 1e-9);
        assertEquals(new Vec3d(-0.1, 1.5, 0.7).distanceTo(head), p.reach, 1e-9);
        assertEquals(0.2, p.openCurl[HandSide.LEFT.ordinal()][0], 1e-9);
        assertEquals(0.8, p.fistCurl[HandSide.RIGHT.ordinal()][4], 1e-9);
        assertEquals(0.5, p.normalizeCurl(HandSide.LEFT, Finger.INDEX, 0.55), 1e-9);
    }

    @Test
    void movingDuringHeightMeasurementRestarts() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        for (int i = 0; i < 30; i++) s.feed(frame(new Vec3d(0, 1.7, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        s.feed(frame(new Vec3d(0, 1.5, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        assertTrue(s.error().isPresent());
        assertTrue(s.stepProgress() < 0.1);
        assertEquals(BODY_HEIGHT, s.step());
    }

    @Test
    void indistinguishableOpenAndFistRestartsFingerMeasurement() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        Vec3d head = new Vec3d(0, 1.6, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        for (int i = 0; i < CalibrationSession.REACH_TICKS; i++) {
            s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(0, 1.5, 0.6), 0.5)));
        }
        for (int i = 0; i < CalibrationSession.SETTLE_TICKS + CalibrationSession.HAND_TICKS; i++) s.feed(frame(head, hand(Vec3d.ZERO, 0.4), hand(Vec3d.ZERO, 0.4)));
        for (int i = 0; i < CalibrationSession.SETTLE_TICKS + CalibrationSession.HAND_TICKS; i++) s.feed(frame(head, hand(Vec3d.ZERO, 0.5), hand(Vec3d.ZERO, 0.5)));
        // A half-closed hand isn't taken as a fist (that's how a bad calibration got recorded): it asks for a full fist.
        assertEquals(FISTS, s.step());
        assertTrue(s.error().orElse("").contains("full fists"));
    }

    @Test
    void untrackedHandsDoNotCountAsSamples() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        Vec3d head = new Vec3d(0, 1.6, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        for (int i = 0; i < 100; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        assertEquals(REACH, s.step());
    }

    @Test
    void wrongStepChoiceIsRejected() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        assertThrows(IllegalStateException.class, s::result, "no result before the steps are done");
    }

    @Test
    void sanitizeRepairsBadValues() {
        CalibrationProfile p = new Gson().fromJson(
                "{\"eyeHeight\":99,\"reach\":-1,\"pinchOn\":0.1,\"pinchOff\":0.5,\"minConfidence\":\"NaN\","
                        + "\"openCurl\":[[0,0]],\"dominantHand\":null,\"schemaVersion\":0}", CalibrationProfile.class).sanitize();
        assertEquals(2.5, p.eyeHeight);
        assertEquals(CalibrationProfile.REACH_MEDIUM, p.reach, 1e-9, "an impossible reach in an old save gets the medium preset");
        assertTrue(p.pinchOn > p.pinchOff);
        assertEquals(HandSide.RIGHT, p.dominantHand);
        assertEquals(2, p.openCurl.length);
        assertEquals(5, p.openCurl[1].length);
        assertEquals(CalibrationProfile.SCHEMA_VERSION, p.schemaVersion);
        assertFalse(Double.isNaN(p.minConfidence));
    }

    @Test
    void profileRoundTripsThroughJson() {
        CalibrationProfile p = new CalibrationProfile();
        p.dominantHand = HandSide.LEFT;
        p.turnMode = CalibrationProfile.TurnMode.SMOOTH;
        p.openCurl[1][2] = 0.33;
        Gson gson = new Gson();
        CalibrationProfile back = gson.fromJson(gson.toJson(p), CalibrationProfile.class).sanitize();
        assertEquals(HandSide.LEFT, back.dominantHand);
        assertEquals(CalibrationProfile.TurnMode.SMOOTH, back.turnMode);
        assertEquals(0.33, back.openCurl[1][2], 1e-9);
    }

    @Test
    void bodyScaleUsesReachWhenSeated() {
        CalibrationProfile p = new CalibrationProfile();
        p.eyeHeight = 1.2;
        p.reach = 0.65;
        assertEquals(0.75, p.bodyScale(), 1e-9);
        p.seated = true;
        assertEquals(1.0, p.bodyScale(), 1e-9);
    }

    @Test
    void degenerateCalibrationFallsBackToRawCurl() {
        CalibrationProfile p = new CalibrationProfile();
        p.openCurl[0][1] = 0.5;
        p.fistCurl[0][1] = 0.52;
        assertEquals(0.7, p.normalizeCurl(HandSide.LEFT, Finger.INDEX, 0.7), 1e-9);
    }

    // ---------------------------------------------------------------- regression: "stuck in training 1/7" (user report)

    /** Runs a full-capability session up to OPEN_HANDS. */
    private static CalibrationSession atHands() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        Vec3d head = new Vec3d(0, 1.6, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        for (int i = 0; i < CalibrationSession.REACH_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(0, 1.5, 0.6), 0.5)));
        assertEquals(OPEN_HANDS, s.step());
        return s;
    }

    private static void hold(CalibrationSession s, HandFrame l, HandFrame r) {
        for (int i = 0; i < CalibrationSession.SETTLE_TICKS + CalibrationSession.HAND_TICKS; i++) s.feed(frame(new Vec3d(0, 1.6, 0), l, r));
    }

    private static HandFrame fist(double thumb) {
        return HandFrame.builder().position(Vec3d.ZERO).allCurls(0.95).curl(com.jjkmod.core.input.Finger.THUMB, thumb).build();
    }

    @Test
    void aThumbOpticalTrackingBarelyMovesDoesNotTrapCalibration() {
        CalibrationSession s = atHands();
        hold(s, hand(Vec3d.ZERO, 0.05), hand(Vec3d.ZERO, 0.05));
        hold(s, fist(0.08), fist(0.08)); // thumbs barely changed; every other finger clearly did
        assertTrue(s.isDone(), "should finish, keeping the default thumb range; step " + s.step());
        assertTrue(s.warnings().stream().anyMatch(w -> w.contains("thumb")));
        CalibrationProfile p = s.result();
        assertEquals(CalibrationProfile.DEFAULT_THUMB_FIST, p.fistCurl[1][0], 1e-9, "thumb keeps its default");
        assertEquals(0.95, p.fistCurl[1][1], 1e-9, "index range was measured");
    }

    @Test
    void aHalfFistIsNeverRecordedAndTheStepCanBeSkipped() {
        CalibrationSession s = atHands();
        hold(s, hand(Vec3d.ZERO, 0.1), hand(Vec3d.ZERO, 0.1));
        assertEquals(FISTS, s.step());
        hold(s, hand(Vec3d.ZERO, 0.3), hand(Vec3d.ZERO, 0.3)); // still opening/closing: not a fist
        assertEquals(FISTS, s.step(), "a half-closed hand must not be recorded as a fist");
        s.skipStep();
        assertTrue(s.isDone(), "the player can always skip");
    }

    @Test
    void handsMustSettleBeforeSampling() {
        CalibrationSession s = atHands();
        // Fingers still moving (alternating) never count, however long it lasts.
        for (int i = 0; i < 200; i++) {
            double v = i % 2 == 0 ? 0.1 : 0.3;
            s.feed(frame(new Vec3d(0, 1.6, 0), hand(Vec3d.ZERO, v), hand(Vec3d.ZERO, v)));
        }
        assertEquals(OPEN_HANDS, s.step());
    }

    @Test
    void postureIsDetectedFromEyeHeight() {
        CalibrationSession seated = new CalibrationSession(FULL, new CalibrationProfile());
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) seated.feed(frame(new Vec3d(0, 1.15, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        seated.skipStep();
        seated.skipStep();
        assertTrue(seated.result().seated);
        CalibrationSession standing = new CalibrationSession(FULL, new CalibrationProfile());
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) standing.feed(frame(new Vec3d(0, 1.62, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        standing.skipStep();
        standing.skipStep();
        assertFalse(standing.result().seated);
    }

    @Test
    void reachWorksWithEitherHand() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.LEFT); // mis-set handedness must not block the step
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(new Vec3d(0, 1.6, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        for (int i = 0; i < CalibrationSession.REACH_TICKS; i++) {
            s.feed(frame(new Vec3d(0, 1.6, 0), HandFrame.UNTRACKED, hand(new Vec3d(-0.1, 1.5, 0.6), 0.5)));
        }
        assertEquals(OPEN_HANDS, s.step(), "the right hand reached forward: that counts");
    }

    @Test
    void oldVersion1CalibrationsAreReset() {
        CalibrationProfile p = new Gson().fromJson("{\"schemaVersion\":1,\"calibrated\":true,\"dominantHand\":\"LEFT\","
                + "\"fistCurl\":[[0.6,1,1,1,1],[0.24,0.47,0.47,0.44,0.44]]}", CalibrationProfile.class).sanitize();
        assertFalse(p.calibrated);
        assertEquals(HandSide.RIGHT, p.dominantHand);
        assertEquals(CalibrationProfile.DEFAULT_THUMB_FIST, p.fistCurl[1][0], 1e-9);
        assertEquals(1.0, p.fistCurl[1][1], 1e-9);
    }

    @Test
    void controllerSensorGuessesDoNotCountAsFingerSamples() {
        CalibrationSession s = atHands();
        HandFrame guess = HandFrame.builder().position(Vec3d.ZERO).allCurls(0.9).confidence(0).build();
        hold(s, guess, guess);
        assertEquals(OPEN_HANDS, s.step());
        assertTrue(s.error().orElse("").contains("controllers down"));
    }

    @Test
    void headsetJitterDoesNotRestartTheHeightMeasurement() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS * 2 && s.step() == BODY_HEIGHT; i++) {
            double jitter = (i % 2 == 0) ? 0 : 0.015; // 1.5 cm jitter every other tick
            s.feed(frame(new Vec3d(0, 1.7 + jitter, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        }
        assertEquals(REACH, s.step(), "jitter must not keep restarting the measurement");
    }

    @Test
    void everySamplingStepCanBeSkipped() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        s.chooseHandedness(HandSide.RIGHT);
        s.choosePosture(false);
        assertEquals(BODY_HEIGHT, s.step());
        s.skipStep();
        assertEquals(REACH, s.step());
        s.skipStep();
        assertEquals(OPEN_HANDS, s.step());
        s.skipStep();
        assertTrue(s.isDone(), "skipping the hand steps skips both");
        for (int i = 0; i < CalibrationSession.STUCK_TICKS; i++) s.feed(frame(new Vec3d(0, 1.6, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        assertFalse(s.seemsStuck(), "a finished session is never stuck");
        CalibrationSession t = atHands();
        for (int i = 0; i < CalibrationSession.STUCK_TICKS; i++) t.feed(frame(new Vec3d(0, 1.6, 0), HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        assertTrue(t.seemsStuck(), "after 30 s the HUD suggests skipping");
    }

    // ---------------------------------------------------------------- short arms (user request, D-073)

    @Test
    void shortArmsCanCompleteTheReachStep() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        Vec3d head = new Vec3d(0, 1.37, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        // A comfortable short reach: 25 cm in front of the face.
        for (int i = 0; i <= CalibrationSession.REACH_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(-0.1, 1.25, 0.25), 0.5)));
        assertEquals(OPEN_HANDS, s.step(), "a 25 cm reach must be enough");
        s.skipStep();
        CalibrationProfile p = s.result();
        assertTrue(p.reach < 0.35, "measured reach " + p.reach);
        assertEquals(0.5, p.reachScale(), 1e-9, "very short arms clamp at half scale");
    }

    @Test
    void shortArmsMakeFrontZoneAndPushSpeedsEasier() {
        CalibrationProfile shortArms = new CalibrationProfile();
        shortArms.reach = CalibrationProfile.REACH_SHORT;
        CalibrationProfile average = new CalibrationProfile();
        Vec3d head = new Vec3d(0, 1.6, 0);
        Vec3d hand = new Vec3d(0, 1.3, 0.35); // chest height, 35 cm forward: a full reach for short arms
        assertEquals(com.jjkmod.core.gesture.Zone.FRONT,
                com.jjkmod.core.gesture.BodyZones.classify(hand, head, 0, shortArms.bodyScale(), shortArms.reachScale()),
                "short arms: a 35 cm reach already counts as in front");
        assertEquals(com.jjkmod.core.gesture.Zone.CHEST,
                com.jjkmod.core.gesture.BodyZones.classify(hand, head, 0, average.bodyScale(), average.reachScale()),
                "average arms: the same point is still the chest");
        assertTrue(shortArms.reachScale() < average.reachScale(), "push/lift speed thresholds scale down with short arms");
    }

    @Test
    void oneGlitchyFrameCantInflateTheReach() {
        CalibrationSession s = new CalibrationSession(FULL, new CalibrationProfile());
        Vec3d head = new Vec3d(0, 1.4, 0);
        for (int i = 0; i < CalibrationSession.HEIGHT_TICKS; i++) s.feed(frame(head, HandFrame.UNTRACKED, HandFrame.UNTRACKED));
        for (int i = 0; i <= CalibrationSession.REACH_TICKS + 1 && s.step() == REACH; i++) {
            // Steady 40 cm reach with one 2 cm jitter frame (still "steady") that would have been the max.
            double jitter = i == 10 ? 0.02 : 0;
            s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(0, 1.3, 0.4 + jitter), 0.5)));
        }
        s.skipStep();
        assertEquals(new Vec3d(0, 1.3, 0.4).distanceTo(head), s.result().reach, 1e-9, "median, not max");
    }

    @Test
    void implausibleReachFromOlderCalibrationsIsReset() {
        CalibrationProfile p = new Gson().fromJson("{\"schemaVersion\":2,\"calibrated\":true,\"reach\":1.028}",
                CalibrationProfile.class).sanitize();
        assertEquals(CalibrationProfile.REACH_MEDIUM, p.reach, 1e-9);
        assertTrue(p.calibrated, "finger ranges are kept");
    }
}
