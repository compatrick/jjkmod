package com.jjkmod.core.gesture;

import com.jjkmod.core.math.Vec3d;

/**
 * Geometry for {@link Zone}s, relative to the head and scaled by the player's calibrated body size.
 * Face zones sit in front of the face so no gesture requires touching the face or headset (spec section 2).
 */
public final class BodyZones {
    private BodyZones() {}

    /** Radius of the face/temple target spheres at reference body scale. */
    public static final double FACE_RADIUS = 0.09;

    public static Zone classify(Vec3d hand, Vec3d head, double headYaw, double scale) {
        return classify(hand, head, headYaw, scale, scale);
    }

    /**
     * @param scale      body (height) scale: vertical and sideways distances, face targets
     * @param reachScale arm-length scale: how far forward chest/waist/front reach (short arms reach less far)
     */
    public static Zone classify(Vec3d hand, Vec3d head, double headYaw, double scale, double reachScale) {
        Vec3d fwd = Vec3d.forwardFromYaw(headYaw);
        Vec3d right = Vec3d.rightFromYaw(headYaw);
        Vec3d rel = hand.sub(head);
        double f = rel.dot(fwd);
        double r = rel.dot(right);
        double u = rel.y();

        // Face targets: nearest sphere wins, so they are mutually exclusive.
        Vec3d eyes = head.add(fwd.scale(0.11 * scale));
        Vec3d mouth = head.add(fwd.scale(0.11 * scale)).add(new Vec3d(0, -0.10 * scale, 0));
        Vec3d templeL = head.add(right.scale(-0.13 * scale));
        Vec3d templeR = head.add(right.scale(0.13 * scale));
        double radius = FACE_RADIUS * scale;
        Zone best = null;
        double bestDist = Double.MAX_VALUE;
        double d;
        if ((d = hand.distanceTo(eyes)) <= radius && d < bestDist) { best = Zone.EYES; bestDist = d; }
        if ((d = hand.distanceTo(mouth)) <= radius && d < bestDist) { best = Zone.MOUTH; bestDist = d; }
        if ((d = hand.distanceTo(templeL)) <= radius && d < bestDist) { best = Zone.TEMPLE; bestDist = d; }
        if ((d = hand.distanceTo(templeR)) <= radius && d < bestDist) { best = Zone.TEMPLE; bestDist = d; }
        if (best != null) return best;

        double fs = reachScale;
        if (u >= -0.55 * scale && u < -0.18 * scale && f >= -0.05 * fs && f <= 0.45 * fs
                && Math.abs(r) <= 0.35 * scale) {
            return Zone.CHEST;
        }
        if (u >= -0.95 * scale && u < -0.55 * scale && f >= -0.15 * fs && f <= 0.6 * fs
                && Math.abs(r) <= 0.5 * scale) {
            return Zone.WAIST;
        }
        if (f > 0.2 * fs && u >= -0.55 * scale && u <= 0.35 * scale) {
            return Zone.FRONT;
        }
        return Zone.NONE;
    }
}
