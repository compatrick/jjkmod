package com.jjkmod.core.calibration;

import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputModeSelector;

/**
 * Per-player calibration and comfort settings (spec sections 2 and 2.1 stage 1).
 * All thresholds are tuning defaults and configurable. Plain fields so Gson can persist it.
 */
public final class CalibrationProfile {
    public static final int SCHEMA_VERSION = 3;
    /** Reference eye height (metres) that the zone geometry is authored against. */
    public static final double REFERENCE_EYE_HEIGHT = 1.6;

    public enum TurnMode { SNAP, SMOOTH }

    public int schemaVersion = SCHEMA_VERSION;
    public boolean calibrated = false;

    // Body
    public HandSide dominantHand = HandSide.RIGHT;
    public boolean seated = false;
    /** Standing (or seated) eye height above the play-space floor. */
    public double eyeHeight = REFERENCE_EYE_HEIGHT;
    /** Comfortable forward reach from the eyes to the palm with the arm extended. */
    public double reach = 0.65;

    // Gesture thresholds (normalized curl/pinch, after per-finger calibration)
    public double extendedMaxCurl = 0.35;
    public double curledMinCurl = 0.65;
    public double pinchOn = 0.8;
    public double pinchOff = 0.4;
    public double minConfidence = 0.6;

    // Locomotion / comfort
    public TurnMode turnMode = TurnMode.SNAP;
    public double snapTurnDegrees = 45.0;
    public double smoothTurnDegreesPerTick = 4.0;
    /** Fraction of eye height the head must drop for physical crouch (standing mode only). */
    public double crouchDropFraction = 0.25;

    public InputModeSelector.Preference inputPreference = InputModeSelector.Preference.AUTO;

    /** Raw curl recorded with the hand fully open / fully closed, per [side][finger]. */
    public double[][] openCurl = {{0, 0, 0, 0, 0}, {0, 0, 0, 0, 0}};
    /**
     * Uncalibrated default: optical hand tracking rarely reports a tucked thumb above ~0.6 curl, so the thumb's
     * default "fist" end is 0.6 (otherwise "thumb curled" could never match). Calibration replaces these (D-070).
     */
    public static final double DEFAULT_THUMB_FIST = 0.6;
    public double[][] fistCurl = defaultFist();

    public static double[][] defaultFist() {
        return new double[][]{{DEFAULT_THUMB_FIST, 1, 1, 1, 1}, {DEFAULT_THUMB_FIST, 1, 1, 1, 1}};
    }

    /** Reference forward reach (metres) matching {@link #REFERENCE_EYE_HEIGHT}. */
    public static final double REFERENCE_REACH = 0.65;

    /**
     * Scale applied to all zone distances so geometry fits the player's body. Standing players scale by eye
     * height; seated players' eye height says little about torso size, so they scale by measured reach.
     */
    /**
     * Arm-length scale (measured reach / reference): forward distances, sign motion speeds and two-hand spans
     * follow the arms, not the height, so players with short arms can make every sign (D-073).
     */
    public double reachScale() {
        return Math.max(0.5, Math.min(1.3, reach / REFERENCE_REACH));
    }

    /** Arm-length presets for the menu (metres of comfortable forward reach). */
    public static final double REACH_SHORT = 0.45, REACH_MEDIUM = 0.65, REACH_LONG = 0.80;

    public double bodyScale() {
        double s = seated ? reach / REFERENCE_REACH : eyeHeight / REFERENCE_EYE_HEIGHT;
        return Math.max(0.4, Math.min(1.6, s));
    }

    /** Maps a raw curl to 0..1 using the player's recorded open-hand and fist values. */
    public double normalizeCurl(HandSide side, Finger finger, double raw) {
        double open = openCurl[side.ordinal()][finger.ordinal()];
        double fist = fistCurl[side.ordinal()][finger.ordinal()];
        double range = fist - open;
        if (Math.abs(range) < 0.05) return clamp01(raw); // degenerate calibration: fall back to raw
        return clamp01((raw - open) / range);
    }

    /** Returns a copy of {@code frame} with curls normalized for this player. */
    public HandFrame normalize(HandSide side, HandFrame frame) {
        if (!frame.tracked()) return frame;
        HandFrame.Builder b = frame.toBuilder();
        for (Finger f : Finger.values()) {
            b.curl(f, normalizeCurl(side, f, frame.curl(f)));
        }
        return b.build();
    }

    /** Repairs values loaded from disk (missing fields, old schema, out-of-range numbers). */
    public CalibrationProfile sanitize() {
        if (dominantHand == null) dominantHand = HandSide.RIGHT;
        if (turnMode == null) turnMode = TurnMode.SNAP;
        if (inputPreference == null) inputPreference = InputModeSelector.Preference.AUTO;
        if (openCurl == null || openCurl.length != 2) openCurl = new double[][]{{0, 0, 0, 0, 0}, {0, 0, 0, 0, 0}};
        if (schemaVersion < 2) {
            // v1 calibrations could record a half-closed fist (sampling started mid-motion) and a mis-clicked
            // handedness: start clean, keep the turn/comfort settings (D-072).
            calibrated = false;
            dominantHand = HandSide.RIGHT;
            openCurl = new double[][]{{0, 0, 0, 0, 0}, {0, 0, 0, 0, 0}};
            fistCurl = defaultFist();
        }
        if (schemaVersion < 3) {
            // v2 reach was measured with the radians/degrees head-yaw bug and a max (not median): keep the finger
            // ranges, but reset an implausible reach to the medium preset (D-076).
            if (reach > 0.9 || reach < 0.3) reach = REACH_MEDIUM;
        }
        if (fistCurl == null || fistCurl.length != 2) fistCurl = defaultFist();
        if (!calibrated) {
            // Older uncalibrated saves stored the old thumb default (1.0): move them to the realistic default.
            for (double[] side : fistCurl) if (side != null && side.length == 5 && side[0] == 1.0) side[0] = DEFAULT_THUMB_FIST;
        }
        for (int s = 0; s < 2; s++) {
            if (openCurl[s] == null || openCurl[s].length != 5) openCurl[s] = new double[]{0, 0, 0, 0, 0};
            if (fistCurl[s] == null || fistCurl[s].length != 5) fistCurl[s] = defaultFist()[s];
        }
        eyeHeight = clamp(eyeHeight, 0.6, 2.5);
        reach = clamp(reach, 0.25, 1.2);
        extendedMaxCurl = clamp(extendedMaxCurl, 0.05, 0.5);
        curledMinCurl = clamp(curledMinCurl, 0.5, 0.95);
        pinchOff = clamp(pinchOff, 0.05, 0.6);
        pinchOn = clamp(pinchOn, Math.max(pinchOff + 0.1, 0.5), 1.0);
        minConfidence = clamp(minConfidence, 0.1, 0.95);
        snapTurnDegrees = clamp(snapTurnDegrees, 10, 180);
        smoothTurnDegreesPerTick = clamp(smoothTurnDegreesPerTick, 0.5, 20);
        crouchDropFraction = clamp(crouchDropFraction, 0.1, 0.5);
        schemaVersion = SCHEMA_VERSION;
        return this;
    }

    private static double clamp01(double v) { return clamp(v, 0, 1); }

    private static double clamp(double v, double lo, double hi) {
        if (Double.isNaN(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }
}
