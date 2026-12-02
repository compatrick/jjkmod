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
        assertEquals(List.of(HANDEDNESS, POSTURE, DONE), s.steps());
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
        assertEquals(List.of(HANDEDNESS, POSTURE, BODY_HEIGHT, REACH, DONE), s.steps());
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
        for (int i = 0; i < CalibrationSession.REACH_TICKS; i++) {
            s.feed(frame(head, HandFrame.UNTRACKED, hand(new Vec3d(-0.1, 1.5, 0.7), 0.5)));
        }
        assertEquals(OPEN_HANDS, s.step());

        for (int i = 0; i < CalibrationSession.HAND_TICKS; i++) {
            s.feed(frame(head, hand(Vec3d.ZERO, 0.2), hand(Vec3d.ZERO, 0.3)));
        }
        assertEquals(FISTS, s.step());
        for (int i = 0; i < CalibrationSession.HAND_TICKS; i++) {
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
        for (int i = 0; i < CalibrationSession.HAND_TICKS; i++) s.feed(frame(head, hand(Vec3d.ZERO, 0.4), hand(Vec3d.ZERO, 0.4)));
        for (int i = 0; i < CalibrationSession.HAND_TICKS; i++) s.feed(frame(head, hand(Vec3d.ZERO, 0.5), hand(Vec3d.ZERO, 0.5)));
        assertEquals(OPEN_HANDS, s.step());
        assertTrue(s.error().orElse("").contains("open from closed"));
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
        assertThrows(IllegalStateException.class, () -> s.choosePosture(false));
        assertThrows(IllegalStateException.class, s::result);
    }

    @Test
    void sanitizeRepairsBadValues() {
        CalibrationProfile p = new Gson().fromJson(
                "{\"eyeHeight\":99,\"reach\":-1,\"pinchOn\":0.1,\"pinchOff\":0.5,\"minConfidence\":\"NaN\","
                        + "\"openCurl\":[[0,0]],\"dominantHand\":null,\"schemaVersion\":0}", CalibrationProfile.class).sanitize();
        assertEquals(2.5, p.eyeHeight);
        assertEquals(0.25, p.reach);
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
        for (int i = 0; i < CalibrationSession.HAND_TICKS; i++) s.feed(frame(new Vec3d(0, 1.6, 0), l, r));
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
    void repeatedUnreadableFistsStopRetryingAfterTwo() {
        CalibrationSession s = atHands();
        for (int round = 0; round < 3 && !s.isDone(); round++) {
            hold(s, hand(Vec3d.ZERO, 0.4), hand(Vec3d.ZERO, 0.4));
            hold(s, hand(Vec3d.ZERO, 0.45), hand(Vec3d.ZERO, 0.45));
        }
        assertTrue(s.isDone(), "never an endless loop: after 2 retries it keeps defaults and finishes");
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
}
