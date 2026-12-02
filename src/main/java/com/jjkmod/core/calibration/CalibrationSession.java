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
    /** Drift (m) from where the measurement started that means the player really moved: it restarts. */
    public static final double MOVED_HEAD = 0.03;
    /** More than this many unreadable fingers (of 10) means the fist wasn't made: measure again (max 2 retries). */
    public static final int MAX_UNREADABLE_FINGERS = 3;
    public static final int MAX_HAND_RETRIES = 2;
    /** After this long without finishing a sampling step, the HUD suggests skipping it (30 s). */
    public static final int STUCK_TICKS = 600;
    /**
     * Forward distance (m) from the head that counts as "reaching" (low, so short arms qualify; D-073). The measured
     * reach is wherever the player comfortably holds the hand still.
     */
    public static final double REACH_START = 0.15;
    /** Hand movement (m/tick) above which the reach isn't being held still. */
    public static final double STEADY_HAND = 0.03;

    private final CalibrationProfile profile;
    private final List<Step> steps = new ArrayList<>();
    private int index = 0;
    private int samples = 0;
    private double accum = 0;
    private double best = 0;
    private Vec3d lastHead;
    private Vec3d lastHand;
    private final List<Double> reachSamples = new ArrayList<>();
    private final double[][] curlSum = new double[2][5];
    private String error;
    private int handRetries;
    private int ticksInStep;
    private final List<String> warnings = new ArrayList<>();

    public CalibrationSession(InputCapabilities caps, CalibrationProfile base) {
        this.profile = copy(base);
        // No click-to-choose steps (clicking in VR with hand tracking is unreliable): signs work with either hand,
        // handedness is a menu setting, and standing/seated is detected from the measured eye height (D-072).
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
    /** Notes for the player after calibration (e.g. fingers that kept their default range). */
    public List<String> warnings() { return List.copyOf(warnings); }

    /** True once a sampling step has run long enough that the player may be stuck. */
    public boolean seemsStuck() {
        return ticksInStep >= STUCK_TICKS && (step() == Step.BODY_HEIGHT || step() == Step.REACH
                || step() == Step.OPEN_HANDS || step() == Step.FISTS);
    }

    /**
     * Skips the current sampling step, keeping sensible defaults (never a dead end). Skipping either hand step skips
     * both and keeps the default finger ranges.
     */
    public void skipStep() {
        switch (step()) {
            case BODY_HEIGHT, REACH -> advance();
            case OPEN_HANDS, FISTS -> {
                CalibrationProfile d = new CalibrationProfile();
                for (int s = 0; s < 2; s++) {
                    profile.openCurl[s] = d.openCurl[s].clone();
                    profile.fistCurl[s] = d.fistCurl[s].clone();
                }
                warnings.add("Finger ranges skipped: using defaults. You can calibrate again from the Jujutsu Menu.");
                index = steps.indexOf(Step.FISTS);
                advance();
            }
            default -> { }
        }
    }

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
            case BODY_HEIGHT -> "Look straight ahead and hold still.";
            case REACH -> "Reach one hand comfortably forward and hold it there. Don't lock your elbow.";
            case OPEN_HANDS -> "Controllers down. Open both hands fully, fingers spread, and hold still.";
            case FISTS -> "Now close both hands into full fists and hold still.";
            case DONE -> "Calibration complete.";
        };
    }

    /** Sets handedness (a setting; no longer a calibration step). */
    public void chooseHandedness(HandSide dominant) {
        profile.dominantHand = dominant;
    }

    /** Overrides the detected posture. */
    public void choosePosture(boolean seated) {
        profile.seated = seated;
        postureChosen = true;
    }

    private boolean postureChosen;
    /** Eye height (m) below which the player is taken to be seated (proposed, D-072). */
    public static final double SEATED_EYE_HEIGHT = 1.3;
    /** Hand steps: settle time before sampling (lets the player change pose), and pose stability required. */
    public static final int SETTLE_TICKS = 20;
    public static final double STEADY_CURL = 0.04;
    /** Open hands: average finger curl (raw, thumb excluded) must be at most this; fists must exceed open by this. */
    public static final double OPEN_MAX = 0.4, FIST_GAIN = 0.25;
    /** A calibrated thumb range smaller than this is noise: the thumb keeps its default range. */
    public static final double TRUSTED_THUMB_RANGE = 0.25;
    private final double[][] lastCurl = new double[2][5];
    private final double[] openMean = new double[2];

    /** Feed one tick of input during sampling steps. Ignored on choice steps. */
    public void feed(InputFrame f) {
        ticksInStep++;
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
        // lastHead anchors where this measurement started: jitter around it is fine, a real move restarts.
        if (lastHead != null && head.distanceTo(lastHead) > MOVED_HEAD) {
            samples = 0;
            accum = 0;
            error = "Hold still while your height is measured.";
            lastHead = head;
        } else {
            if (lastHead == null) lastHead = head;
            accum += head.y();
            samples++;
        }
        if (samples >= HEIGHT_TICKS) {
            profile.eyeHeight = accum / samples;
            if (!postureChosen) profile.seated = profile.eyeHeight < SEATED_EYE_HEIGHT;
            advance();
        }
    }

    private void sampleReach(InputFrame f) {
        HandFrame a = f.left(), b = f.right();
        double fa = a.tracked() ? a.position().sub(f.headPosition()).dot(f.headForward()) : -9;
        double fb = b.tracked() ? b.position().sub(f.headPosition()).dot(f.headForward()) : -9;
        HandFrame hand = fa >= fb ? a : b; // either hand: whichever reaches further forward
        if (!hand.tracked()) {
            samples = 0;
            error = "Your hand isn't being tracked. Keep it in view.";
            return;
        }
        double fwd = hand.position().sub(f.headPosition()).dot(f.headForward());
        boolean steadyHand = lastHand == null || hand.position().distanceTo(lastHand) <= STEADY_HAND;
        lastHand = hand.position();
        if (fwd < REACH_START || !steadyHand) {
            samples = 0;
            best = 0;
            reachSamples.clear();
            return;
        }
        // Median of the steady samples: one glitchy frame can't inflate the reach (a 1.03 m "reach" was recorded).
        reachSamples.add(hand.position().distanceTo(f.headPosition()));
        if (++samples >= REACH_TICKS) {
            java.util.List<Double> sorted = new ArrayList<>(reachSamples);
            java.util.Collections.sort(sorted);
            profile.reach = Math.max(0.3, Math.min(0.9, sorted.get(sorted.size() / 2)));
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
        if (l.confidence() < profile.minConfidence || r.confidence() < profile.minConfidence) {
            // Controllers in hand only report coarse sensor guesses, not real finger positions.
            samples = 0;
            clearCurls();
            error = "Put the controllers down so your fingers are tracked.";
            return;
        }
        // Wait for the pose: a settle period, then the hands must be steady and clearly open (or clearly closed).
        boolean steady = true;
        for (HandSide side : HandSide.values()) {
            HandFrame h = side == HandSide.LEFT ? l : r;
            for (Finger fi : Finger.values()) {
                double v = h.curl(fi);
                if (Math.abs(v - lastCurl[side.ordinal()][fi.ordinal()]) > STEADY_CURL) steady = false;
                lastCurl[side.ordinal()][fi.ordinal()] = v;
            }
        }
        if (ticksInStep <= SETTLE_TICKS) return;
        boolean opening = step() == Step.OPEN_HANDS;
        boolean posed = true;
        for (HandSide side : HandSide.values()) {
            double mean = fingerMean(side == HandSide.LEFT ? l : r);
            posed &= opening ? mean <= OPEN_MAX : mean >= openMean[side.ordinal()] + FIST_GAIN;
        }
        if (!steady || !posed) {
            samples = 0;
            clearCurls();
            error = opening ? "Open both hands fully and hold them still." : "Close both hands into full fists and hold them still.";
            return;
        }
        error = null;
        for (Finger fi : Finger.values()) {
            curlSum[HandSide.LEFT.ordinal()][fi.ordinal()] += l.curl(fi);
            curlSum[HandSide.RIGHT.ordinal()][fi.ordinal()] += r.curl(fi);
        }
        if (++samples < HAND_TICKS) return;
        if (opening) {
            openMean[0] = meanOf(curlSum[0], samples);
            openMean[1] = meanOf(curlSum[1], samples);
        }

        double[][] target = step() == Step.OPEN_HANDS ? profile.openCurl : profile.fistCurl;
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < 5; i++) target[s][i] = curlSum[s][i] / samples;
        }
        if (step() == Step.FISTS) {
            List<String> unreadable = new ArrayList<>();
            for (HandSide side : HandSide.values()) {
                for (Finger fi : Finger.values()) {
                    double range = profile.fistCurl[side.ordinal()][fi.ordinal()] - profile.openCurl[side.ordinal()][fi.ordinal()];
                    if (range < (fi == Finger.THUMB ? TRUSTED_THUMB_RANGE : MIN_FINGER_RANGE)) {
                        unreadable.add(side.name().toLowerCase() + " " + fi.name().toLowerCase());
                    }
                }
            }
            long notThumbs = unreadable.stream().filter(n -> !n.endsWith("thumb")).count();
            if (notThumbs > MAX_UNREADABLE_FINGERS && handRetries < MAX_HAND_RETRIES) {
                // Most fingers didn't change: the fist probably wasn't made. Measure both ends again (limited retries).
                handRetries++;
                index = steps.indexOf(Step.OPEN_HANDS);
                resetSampling();
                error = "Couldn't tell open from closed for your " + unreadable.get(0)
                        + ". Let's measure open hands again (make a full fist next).";
                return;
            }
            // A few fingers the tracker can't resolve keep their default range instead of trapping the player.
            CalibrationProfile d = new CalibrationProfile();
            for (HandSide side : HandSide.values()) {
                for (Finger fi : Finger.values()) {
                    String name = side.name().toLowerCase() + " " + fi.name().toLowerCase();
                    if (unreadable.contains(name)) {
                        profile.openCurl[side.ordinal()][fi.ordinal()] = d.openCurl[side.ordinal()][fi.ordinal()];
                        profile.fistCurl[side.ordinal()][fi.ordinal()] = d.fistCurl[side.ordinal()][fi.ordinal()];
                    }
                }
            }
            if (!unreadable.isEmpty()) warnings.add("Kept default range for: " + String.join(", ", unreadable));
        }
        advance();
    }

    /** Average curl of index..pinky (the thumb moves little under optical tracking). */
    private static double fingerMean(HandFrame h) {
        return (h.curl(Finger.INDEX) + h.curl(Finger.MIDDLE) + h.curl(Finger.RING) + h.curl(Finger.PINKY)) / 4.0;
    }

    private static double meanOf(double[] sums, int n) {
        return (sums[1] + sums[2] + sums[3] + sums[4]) / (4.0 * n);
    }

    // ---------------------------------------------------------------- helpers

    private void advance() {
        index = Math.min(index + 1, steps.size() - 1);
        resetSampling();
    }

    private void resetSampling() {
        ticksInStep = 0;
        samples = 0;
        accum = 0;
        best = 0;
        lastHead = null;
        lastHand = null;
        reachSamples.clear();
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
