package com.jjkmod.core.gesture;

import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.math.Vec3d;

import java.util.EnumMap;
import java.util.Map;

/**
 * Pose requirements for one hand. Immutable after construction.
 *
 * <p>Pinch semantics: {@code pinch == null} means "don't care"; {@link #NO_PINCH} means "no finger may be pinched";
 * otherwise exactly that finger must be pinched and every other pinch must be released.
 */
public final class HandConstraint {
    /** Sentinel used for "pinch": "none". */
    public static final Finger NO_PINCH = Finger.THUMB;

    private final Map<Finger, FingerState> fingers;
    private final Finger pinch;
    private final Zone zone;
    private final PalmDirection palm;
    private final MotionKind motion;
    private final double minSpeed;
    private final double maxSpeed;

    public HandConstraint(Map<Finger, FingerState> fingers, Finger pinch, Zone zone, PalmDirection palm,
                          MotionKind motion, double minSpeed, double maxSpeed) {
        EnumMap<Finger, FingerState> copy = new EnumMap<>(Finger.class);
        for (Finger f : Finger.values()) copy.put(f, fingers.getOrDefault(f, FingerState.ANY));
        this.fingers = copy;
        this.pinch = pinch;
        this.zone = zone == null ? Zone.ANY : zone;
        this.palm = palm == null ? PalmDirection.ANY : palm;
        this.motion = motion == null ? MotionKind.ANY : motion;
        this.minSpeed = minSpeed;
        this.maxSpeed = maxSpeed;
    }

    public FingerState finger(Finger f) { return fingers.get(f); }
    public Finger pinch() { return pinch; }
    public Zone zone() { return zone; }
    public PalmDirection palm() { return palm; }
    public MotionKind motion() { return motion; }
    public double minSpeed() { return minSpeed; }
    public double maxSpeed() { return maxSpeed; }

    /** Does a (calibration-normalized) hand frame satisfy this constraint? */
    public boolean matches(HandFrame hand, Vec3d head, double headYaw, CalibrationProfile p) {
        if (!hand.tracked() || hand.confidence() < p.minConfidence) return false;

        for (Finger f : Finger.values()) {
            double c = hand.curl(f);
            switch (fingers.get(f)) {
                case EXTENDED -> { if (c > p.extendedMaxCurl) return false; }
                case CURLED -> { if (c < p.curledMinCurl) return false; }
                case ANY -> { }
            }
        }

        if (pinch != null) {
            for (Finger f : Finger.PINCHABLE) {
                double v = hand.pinch(f);
                if (f == pinch) {
                    if (v < p.pinchOn) return false;
                } else if (v > p.pinchOff) {
                    return false;
                }
            }
        }

        if (zone != Zone.ANY && BodyZones.classify(hand.position(), head, headYaw, p.bodyScale()) != zone) return false;

        Vec3d fwd = Vec3d.forwardFromYaw(headYaw);
        if (palm != PalmDirection.ANY && PalmDirection.classify(hand.palmNormal(), fwd) != palm) return false;

        Vec3d v = hand.velocity();
        return switch (motion) {
            case ANY -> true;
            case STILL -> v.length() <= maxSpeed;
            case UP -> v.y() >= minSpeed;
            case DOWN -> -v.y() >= minSpeed;
            case LATERAL -> Math.abs(v.dot(Vec3d.rightFromYaw(headYaw))) >= minSpeed;
            case FORWARD -> v.dot(fwd) >= minSpeed;
        };
    }

    /**
     * Conservative static check: could a single hand pose satisfy both constraints at once?
     * Returns true unless some requirement provably excludes the other.
     */
    public boolean couldOverlap(HandConstraint o) {
        for (Finger f : Finger.values()) {
            if (fingers.get(f).incompatibleWith(o.fingers.get(f))) return false;
        }
        if (pinch != null && o.pinch != null && pinch != o.pinch) return false;
        if (zone.incompatibleWith(o.zone)) return false;
        if (palm.incompatibleWith(o.palm)) return false;
        return motionCouldOverlap(this, o) && motionCouldOverlap(o, this);
    }

    private static boolean motionCouldOverlap(HandConstraint a, HandConstraint b) {
        if (a.motion == MotionKind.STILL && b.motion != MotionKind.STILL && b.motion != MotionKind.ANY) {
            // Moving at >= b.minSpeed along an axis implies total speed >= b.minSpeed.
            return b.minSpeed <= a.maxSpeed;
        }
        return !(a.motion == MotionKind.UP && b.motion == MotionKind.DOWN);
    }
}
