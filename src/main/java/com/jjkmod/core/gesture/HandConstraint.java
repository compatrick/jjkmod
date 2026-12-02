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

        if (zone != Zone.ANY && BodyZones.classify(hand.position(), head, headYaw, p.bodyScale(), p.reachScale()) != zone) return false;

        Vec3d fwd = Vec3d.forwardFromYaw(headYaw);
        if (palm != PalmDirection.ANY && PalmDirection.classify(hand.palmNormal(), fwd) != palm) return false;

        Vec3d v = hand.velocity();
        double min = minSpeed * p.reachScale(); // shorter arms move the hand more slowly for the same effort
        return switch (motion) {
            case ANY -> true;
            case STILL -> v.length() <= maxSpeed;
            case UP -> v.y() >= min;
            case DOWN -> -v.y() >= min;
            case LATERAL -> Math.abs(v.dot(Vec3d.rightFromYaw(headYaw))) >= min;
            case FORWARD -> v.dot(fwd) >= min;
        };
    }

    /** One line of live feedback: what is required and whether the current hand satisfies it. */
    public record Check(String requirement, boolean ok) {}

    /**
     * Per-requirement breakdown for the Hand Sign Guide's live feedback (spec 2.1: "highlighting incorrectly
     * positioned fingers or low-confidence tracking"). Uses exactly the same thresholds as {@link #matches}.
     */
    public java.util.List<Check> explain(HandFrame hand, Vec3d head, double headYaw, CalibrationProfile p) {
        java.util.List<Check> out = new java.util.ArrayList<>();
        boolean tracked = hand.tracked();
        out.add(new Check("Hand tracked", tracked));
        out.add(new Check("Tracking confidence", tracked && hand.confidence() >= p.minConfidence));
        for (Finger f : Finger.values()) {
            FingerState want = fingers.get(f);
            if (want == FingerState.ANY) continue;
            double c = hand.curl(f);
            boolean ok = tracked && (want == FingerState.EXTENDED ? c <= p.extendedMaxCurl : c >= p.curledMinCurl);
            out.add(new Check(cap(f.name()) + " " + want.name().toLowerCase(java.util.Locale.ROOT), ok));
        }
        if (pinch != null) {
            boolean ok = tracked;
            for (Finger f : Finger.PINCHABLE) {
                double v = hand.pinch(f);
                ok &= f == pinch ? v >= p.pinchOn : v <= p.pinchOff;
            }
            out.add(new Check(pinch == NO_PINCH ? "No fingertips pinched" : "Thumb pinching " + cap(pinch.name()), ok));
        }
        if (zone != Zone.ANY) {
            Zone actual = BodyZones.classify(hand.position(), head, headYaw, p.bodyScale(), p.reachScale());
            out.add(new Check("Hand near " + zone.name().toLowerCase(java.util.Locale.ROOT), tracked && actual == zone));
        }
        Vec3d fwd = Vec3d.forwardFromYaw(headYaw);
        if (palm != PalmDirection.ANY) {
            out.add(new Check("Palm facing " + palm.name().toLowerCase(java.util.Locale.ROOT),
                    tracked && PalmDirection.classify(hand.palmNormal(), fwd) == palm));
        }
        if (motion != MotionKind.ANY) {
            Vec3d v = hand.velocity();
            double min = minSpeed * p.reachScale();
            boolean ok = tracked && switch (motion) {
                case STILL -> v.length() <= maxSpeed;
                case UP -> v.y() >= min;
                case DOWN -> -v.y() >= min;
                case LATERAL -> Math.abs(v.dot(Vec3d.rightFromYaw(headYaw))) >= min;
                case FORWARD -> v.dot(fwd) >= min;
                case ANY -> true;
            };
            out.add(new Check(describeMotion(), ok));
        }
        return out;
    }

    /** Precise, human-readable requirements (no live data), for the guide's instruction panel. */
    public java.util.List<String> describe() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Finger f : Finger.values()) {
            FingerState s = fingers.get(f);
            if (s != FingerState.ANY) out.add(cap(f.name()) + ": " + s.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (pinch == NO_PINCH) out.add("No fingertips touching the thumb");
        else if (pinch != null) out.add("Thumb tip touching the " + pinch.name().toLowerCase(java.util.Locale.ROOT) + " tip");
        if (zone != Zone.ANY) out.add("Position: near your " + zone.name().toLowerCase(java.util.Locale.ROOT));
        if (palm != PalmDirection.ANY) out.add("Palm facing " + palm.name().toLowerCase(java.util.Locale.ROOT));
        if (motion != MotionKind.ANY) out.add(describeMotion());
        return out;
    }

    private String describeMotion() {
        return switch (motion) {
            case STILL -> "Keep the hand still";
            case UP -> String.format(java.util.Locale.ROOT, "Lift upward briskly (>= %.1f m/s)", minSpeed);
            case DOWN -> String.format(java.util.Locale.ROOT, "Move downward briskly (>= %.1f m/s)", minSpeed);
            case LATERAL -> String.format(java.util.Locale.ROOT, "Flick sideways (>= %.1f m/s)", minSpeed);
            case FORWARD -> String.format(java.util.Locale.ROOT, "Push forward (>= %.1f m/s)", minSpeed);
            case ANY -> "Any movement";
        };
    }

    private static String cap(String s) {
        return s.charAt(0) + s.substring(1).toLowerCase(java.util.Locale.ROOT);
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
