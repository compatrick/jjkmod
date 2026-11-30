package com.jjkmod.core.calibration;

import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Interactive calibration (tutorial stage 1, spec section 2.1): handedness, standing/seated, body height,
 * reach and per-finger open/closed range. Steps that need hardware the player does not have are skipped,
 * so desktop and controller players get an equivalent (shorter) flow.
 */
public final class CalibrationSession {
    public enum Step {
        HANDEDNESS, POSTURE, BODY_HEIGHT, REACH, OPEN_HANDS, FISTS, DONE
    }

    /** Ticks of steady samples needed for sampling steps (2 s at 20 TPS for height/reach, 1 s for hands). */
    public static final int HEIGHT_TICKS = 40;
    public static final int REACH_TICKS = 30;
    public static final int HAND_TICKS = 20;
    /** Minimum raw difference between open and fist required per finger. */
    public static final double MIN_FINGER_RANGE = 0.2;
    /** Head speed (m/tick) above which height samples are rejected. */
    public static final double STILL_HEAD = 0.01;
    /** Forward distance (m) the hand must be from the head before reach sampling starts. */
    public static final double REACH_START = 0.35;

    private final CalibrationProfile profile;
    private final List<Step> steps = new ArrayList<>();
    private int index = 0;
    private int samples = 0;
    private double accum = 0;
    private double best = 0;
    private Vec3d lastHead;
    private final double[][] curlSum = new double[2][5];
    private String error;

    public CalibrationSession(InputCapabilities caps, CalibrationProfile base) {
        this.profile = copy(base);
        steps.add(Step.HANDEDNESS);
        steps.add(Step.POSTURE);
        if (caps.handPoses()) {
            steps.add(Step.BODY_HEIGHT);
            steps.add(Step.REACH);
        }
        if (caps.fingerTracking()) {
            steps.add(Step.OPEN_HANDS);
            steps.add(Step.FISTS);
        }
        steps.add(Step.DONE);
    }

    public Step step() { return steps.get(index); }
    public List<Step> steps() { return List.copyOf(steps); }
    public boolean isDone() { return step() == Step.DONE; }
    public Optional<String> error() { return Optional.ofNullable(error); }

    /** Progress 0..1 within the current sampling step. */
    public double stepProgress() {
        return switch (step()) {
            case BODY_HEIGHT -> samples / (double) HEIGHT_TICKS;
            case REACH -> samples / (double) REACH_TICKS;
            case OPEN_HANDS, FISTS -> samples / (double) HAND_TICKS;
            case DONE -> 1;
            default -> 0;
        };
    }

    public String instruction() {
        return switch (step()) {
            case HANDEDNESS -> "Choose your dominant hand.";
            case POSTURE -> "Are you playing standing or seated?";
            case BODY_HEIGHT -> profile.seated
                    ? "Sit comfortably and look straight ahead. Hold still."
                    : "Stand up straight and look straight ahead. Hold still.";
            case REACH -> "Reach your dominant hand comfortably forward and hold it there. Don't lock your elbow.";
            case OPEN_HANDS -> "Open both hands fully, fingers spread, and hold.";
            case FISTS -> "Close both hands into relaxed fists and hold.";
            case DONE -> "Calibration complete.";
        };
    }

    public void chooseHandedness(HandSide dominant) {
        requireStep(Step.HANDEDNESS);
        profile.dominantHand = dominant;
        advance();
    }

    public void choosePosture(boolean seated) {
        requireStep(Step.POSTURE);
        profile.seated = seated;
        advance();
    }

    /** Feed one tick of input during sampling steps. Ignored on choice steps. */
    public void feed(InputFrame f) {
        switch (step()) {
            case BODY_HEIGHT -> sampleHeight(f);
            case REACH -> sampleReach(f);
            case OPEN_HANDS, FISTS -> sampleHands(f);
            default -> { }
        }
    }

    /** Restart the current step (e.g. after an error or if the player moved). */
    public void restartStep() {
        resetSampling();
    }

    /** Returns the calibrated profile. Only valid once {@link #isDone()}. */
    public CalibrationProfile result() {
        if (!isDone()) throw new IllegalStateException("Calibration not finished");
        profile.calibrated = true;
        return profile.sanitize();
    }

    // ---------------------------------------------------------------- sampling

    private void sampleHeight(InputFrame f) {
        Vec3d head = f.headPosition();
        if (lastHead != null && head.distanceTo(lastHead) > STILL_HEAD) {
            // Moved: start over so the measurement reflects a steady posture.
            samples = 0;
            accum = 0;
            error = "Hold still while your height is measured.";
        } else {
            accum += head.y();
            samples++;
        }
        lastHead = head;
        if (samples >= HEIGHT_TICKS) {
            profile.eyeHeight = accum / samples;
            advance();
        }
    }

    private void sampleReach(InputFrame f) {
        HandFrame hand = f.hand(profile.dominantHand);
        if (!hand.tracked()) {
            samples = 0;
            error = "Your hand isn't being tracked. Keep it in view.";
            return;
        }
        double fwd = hand.position().sub(f.headPosition()).dot(f.headForward());
        if (fwd < REACH_START) {
            samples = 0;
            return;
        }
        best = Math.max(best, hand.position().distanceTo(f.headPosition()));
        if (++samples >= REACH_TICKS) {
            profile.reach = best;
            advance();
        }
    }

    private void sampleHands(InputFrame f) {
        HandFrame l = f.left(), r = f.right();
        if (!l.tracked() || !r.tracked()) {
            samples = 0;
            clearCurls();
            error = "Both hands must be visible to the headset.";
            return;
        }
        for (Finger fi : Finger.values()) {
            curlSum[HandSide.LEFT.ordinal()][fi.ordinal()] += l.curl(fi);
            curlSum[HandSide.RIGHT.ordinal()][fi.ordinal()] += r.curl(fi);
        }
        if (++samples < HAND_TICKS) return;

        double[][] target = step() == Step.OPEN_HANDS ? profile.openCurl : profile.fistCurl;
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < 5; i++) target[s][i] = curlSum[s][i] / samples;
        }
        if (step() == Step.FISTS) {
            for (HandSide side : HandSide.values()) {
                for (Finger fi : Finger.values()) {
                    double range = profile.fistCurl[side.ordinal()][fi.ordinal()] - profile.openCurl[side.ordinal()][fi.ordinal()];
                    if (range < MIN_FINGER_RANGE) {
                        String msg = "Couldn't tell open from closed for your " + side.name().toLowerCase() + " "
                                + fi.name().toLowerCase() + ". Let's measure open hands again.";
                        // Go back to OPEN_HANDS so both ends are re-measured together.
                        index = steps.indexOf(Step.OPEN_HANDS);
                        resetSampling();
                        error = msg;
                        return;
                    }
                }
            }
        }
        advance();
    }

    // ---------------------------------------------------------------- helpers

    private void advance() {
        index = Math.min(index + 1, steps.size() - 1);
        resetSampling();
    }

    private void resetSampling() {
        samples = 0;
        accum = 0;
        best = 0;
        lastHead = null;
        error = null;
        clearCurls();
    }

    private void clearCurls() {
        for (double[] row : curlSum) java.util.Arrays.fill(row, 0);
    }

    private void requireStep(Step s) {
        if (step() != s) throw new IllegalStateException("Expected step " + s + " but was " + step());
    }

    private static CalibrationProfile copy(CalibrationProfile p) {
        CalibrationProfile c = new CalibrationProfile();
        c.dominantHand = p.dominantHand;
        c.seated = p.seated;
        c.eyeHeight = p.eyeHeight;
        c.reach = p.reach;
        c.extendedMaxCurl = p.extendedMaxCurl;
        c.curledMinCurl = p.curledMinCurl;
        c.pinchOn = p.pinchOn;
        c.pinchOff = p.pinchOff;
        c.minConfidence = p.minConfidence;
        c.turnMode = p.turnMode;
        c.snapTurnDegrees = p.snapTurnDegrees;
        c.smoothTurnDegreesPerTick = p.smoothTurnDegreesPerTick;
        c.crouchDropFraction = p.crouchDropFraction;
        c.inputPreference = p.inputPreference;
        for (int s = 0; s < 2; s++) {
            c.openCurl[s] = p.openCurl[s].clone();
            c.fistCurl[s] = p.fistCurl[s].clone();
        }
        return c;
    }
}
