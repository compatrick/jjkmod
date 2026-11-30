package com.jjkmod.core.input;

import com.jjkmod.core.math.Vec3d;

import java.util.Arrays;

/**
 * One tick of tracking data for one hand, in room space (metres, +Y up).
 *
 * @param tracked    false when the runtime has lost the hand entirely
 * @param confidence 0..1 tracking confidence reported (or estimated) by the provider
 * @param position   palm centre position
 * @param palmNormal unit vector pointing out of the palm
 * @param velocity   palm velocity in metres/second
 * @param curl       per {@link Finger} curl, 0 = fully extended, 1 = fully curled (raw, before calibration)
 * @param pinch      thumb-to-finger pinch strength for INDEX, MIDDLE, RING, PINKY, 0 = apart, 1 = touching
 */
public record HandFrame(boolean tracked, double confidence, Vec3d position, Vec3d palmNormal, Vec3d velocity,
                        double[] curl, double[] pinch) {

    public HandFrame {
        if (curl.length != Finger.values().length) throw new IllegalArgumentException("curl must have 5 entries");
        if (pinch.length != Finger.PINCHABLE.length) throw new IllegalArgumentException("pinch must have 4 entries");
        curl = curl.clone();
        pinch = pinch.clone();
    }

    public static final HandFrame UNTRACKED = new HandFrame(false, 0, Vec3d.ZERO, Vec3d.UP, Vec3d.ZERO,
            new double[5], new double[4]);

    public double curl(Finger f) { return curl[f.ordinal()]; }

    public double pinch(Finger f) {
        int i = f.pinchIndex();
        if (i < 0) throw new IllegalArgumentException("thumb has no pinch value");
        return pinch[i];
    }

    @Override public double[] curl() { return curl.clone(); }
    @Override public double[] pinch() { return pinch.clone(); }

    public Builder toBuilder() { return new Builder(this); }
    public static Builder builder() { return new Builder(); }

    @Override
    public String toString() {
        return "HandFrame[tracked=" + tracked + ", conf=" + confidence + ", pos=" + position + ", palm=" + palmNormal
                + ", vel=" + velocity + ", curl=" + Arrays.toString(curl) + ", pinch=" + Arrays.toString(pinch) + "]";
    }

    /** Mutable builder, mainly for providers and tests. Defaults to a tracked, relaxed hand. */
    public static final class Builder {
        private boolean tracked = true;
        private double confidence = 1.0;
        private Vec3d position = Vec3d.ZERO;
        private Vec3d palmNormal = new Vec3d(1, 0, 0);
        private Vec3d velocity = Vec3d.ZERO;
        private final double[] curl = {0.5, 0.5, 0.5, 0.5, 0.5};
        private final double[] pinch = {0.2, 0.2, 0.2, 0.2};

        private Builder() {}

        private Builder(HandFrame f) {
            tracked = f.tracked; confidence = f.confidence; position = f.position;
            palmNormal = f.palmNormal; velocity = f.velocity;
            System.arraycopy(f.curl, 0, curl, 0, 5);
            System.arraycopy(f.pinch, 0, pinch, 0, 4);
        }

        public Builder tracked(boolean v) { tracked = v; return this; }
        public Builder confidence(double v) { confidence = v; return this; }
        public Builder position(Vec3d v) { position = v; return this; }
        public Builder palmNormal(Vec3d v) { palmNormal = v.normalize(); return this; }
        public Builder velocity(Vec3d v) { velocity = v; return this; }
        public Builder curl(Finger f, double v) { curl[f.ordinal()] = v; return this; }
        public Builder allCurls(double v) { Arrays.fill(curl, v); return this; }
        public Builder pinch(Finger f, double v) { pinch[f.pinchIndex()] = v; return this; }
        public Builder allPinches(double v) { Arrays.fill(pinch, v); return this; }

        public HandFrame build() {
            return new HandFrame(tracked, confidence, position, palmNormal, velocity, curl, pinch);
        }
    }
}
