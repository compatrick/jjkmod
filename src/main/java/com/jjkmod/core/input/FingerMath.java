package com.jjkmod.core.input;

import com.jjkmod.core.math.Vec3d;

/**
 * Converts SteamVR hand-skeleton data into the mod's {@link HandFrame} finger fields. Pure, so it is unit tested.
 *
 * <p>OpenVR hand skeleton bone indices: thumb tip 5, index tip 10, middle tip 15, ring tip 20, pinky tip 25.
 */
public final class FingerMath {
    private FingerMath() {}

    public static final int THUMB_TIP = 5, INDEX_TIP = 10, MIDDLE_TIP = 15, RING_TIP = 20, PINKY_TIP = 25;
    public static final int BONE_COUNT = 31;
    /** Thumb-to-fingertip distance (metres) that counts as fully pinched, and as fully apart. */
    public static final double PINCH_CLOSED = 0.015, PINCH_OPEN = 0.055;

    /** 1 when the tips touch, 0 when they are {@link #PINCH_OPEN} apart or more. */
    public static double pinchStrength(Vec3d thumbTip, Vec3d fingerTip) {
        double d = thumbTip.distanceTo(fingerTip);
        double t = (d - PINCH_CLOSED) / (PINCH_OPEN - PINCH_CLOSED);
        return 1.0 - Math.max(0, Math.min(1, t));
    }

    /** Pinch strengths for index, middle, ring, pinky from the 31 bone positions (model space). */
    public static double[] pinches(Vec3d[] bones) {
        if (bones == null || bones.length < BONE_COUNT) return new double[4];
        Vec3d thumb = bones[THUMB_TIP];
        return new double[]{
                pinchStrength(thumb, bones[INDEX_TIP]),
                pinchStrength(thumb, bones[MIDDLE_TIP]),
                pinchStrength(thumb, bones[RING_TIP]),
                pinchStrength(thumb, bones[PINKY_TIP])};
    }

    /** Clamps SteamVR curls (thumb, index, middle, ring, pinky; 0 = open, 1 = fist) into a safe array. */
    public static double[] curls(float[] raw) {
        double[] out = new double[5];
        for (int i = 0; i < 5; i++) out[i] = raw == null || i >= raw.length ? 0.5 : Math.max(0, Math.min(1, raw[i]));
        return out;
    }

    /**
     * Tracking confidence from the SteamVR skeletal tracking level: 0 Estimated (no real finger data: unusable),
     * 1 Partial (e.g. capacitive controllers), 2 Full (optical hand tracking or finger-tracking controllers).
     */
    /**
     * Confidence for an "Estimated" skeleton whose finger values come from real controller sensors (confirmed by
     * {@link LiveCheck}): just above the default 0.6 threshold, so it is used but ranks below Partial/Full (D-066).
     */
    public static final double ESTIMATED_LIVE_CONFIDENCE = 0.65;

    /**
     * Tells real sensor-driven finger values apart from a frozen or canned skeleton: a hand counts as live once any
     * finger's curl has been seen to move by at least {@link #LIVE_RANGE}.
     */
    public static final class LiveCheck {
        public static final double LIVE_RANGE = 0.3;
        private final double[] min = {1, 1, 1, 1, 1};
        private final double[] max = {0, 0, 0, 0, 0};
        private boolean live;

        public boolean update(double[] curls) {
            for (int f = 0; f < Math.min(5, curls.length); f++) {
                min[f] = Math.min(min[f], curls[f]);
                max[f] = Math.max(max[f], curls[f]);
                if (max[f] - min[f] >= LIVE_RANGE) live = true;
            }
            return live;
        }

        public boolean live() { return live; }
    }

    public static double confidence(int trackingLevel) {
        return switch (trackingLevel) {
            case 2 -> 1.0;
            case 1 -> 0.75;
            default -> 0.0;
        };
    }
}
