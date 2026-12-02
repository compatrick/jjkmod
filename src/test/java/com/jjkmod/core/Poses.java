package com.jjkmod.core;

import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;

/**
 * Test fixtures: a 1.6 m (eye height) player at the origin facing yaw 0 (+Z forward, -X to the right).
 * Left hand sits at +X, right hand at -X.
 */
public final class Poses {
    private Poses() {}

    public static final Vec3d HEAD = new Vec3d(0, 1.6, 0);
    public static final Vec3d LEFT_WAIST = new Vec3d(0.15, 0.85, 0.2);
    public static final Vec3d RIGHT_WAIST = new Vec3d(-0.15, 0.85, 0.2);
    public static final Vec3d LEFT_SIDE = new Vec3d(0.25, 0.85, 0.0);
    public static final Vec3d RIGHT_SIDE = new Vec3d(-0.25, 0.85, 0.0);
    /** Unit vector to the player's right at yaw 0. */
    public static final Vec3d RIGHT = new Vec3d(-1, 0, 0);
    public static final Vec3d FORWARD = new Vec3d(0, 0, 1);

    public static InputFrame frame(long tick, HandFrame left, HandFrame right) {
        return new InputFrame(tick, HEAD, 0, left, right);
    }

    public static InputFrame frame(long tick, Vec3d head, HandFrame left, HandFrame right) {
        return new InputFrame(tick, head, 0, left, right);
    }

    /** Thumb pinching the given finger; other fingers apart; finger curls neutral. */
    public static HandFrame pinch(Finger f, Vec3d at) {
        return HandFrame.builder().position(at).allCurls(0.5).allPinches(0.1).pinch(f, 0.95)
                .palmNormal(new Vec3d(0, -0.3, 1)).build();
    }

    public static HandFrame openPalmUp(Vec3d at) {
        return HandFrame.builder().position(at).allCurls(0.1).allPinches(0.1).palmNormal(Vec3d.UP).build();
    }

    /** Relaxed hand hanging at the side: half-bent fingers, palm facing the thigh. */
    public static HandFrame resting(Vec3d at, boolean left) {
        return HandFrame.builder().position(at).allCurls(0.45).allPinches(0.3)
                .palmNormal(new Vec3d(left ? -1 : 1, 0, 0)).build();
    }

    /** Emergency menu (D-077): an open hand held just in front of the mouth (head at HEAD, facing +Z). */
    public static final Vec3d MOUTH = new Vec3d(0.02, 1.5, 0.11);

    public static HandFrame openAtMouth() {
        return HandFrame.builder().position(MOUTH).allCurls(0.1).allPinches(0.1).palmNormal(new Vec3d(0, 0, -1)).build();
    }

    /** All fingers extended except a curled pinky (the old emergency pose; now means nothing on its own). */
    public static HandFrame pinkyCurled(Vec3d at) {
        return HandFrame.builder().position(at).allCurls(0.1).curl(Finger.PINKY, 0.9).allPinches(0.1)
                .palmNormal(FORWARD).build();
    }

    public static HandFrame untracked() {
        return HandFrame.UNTRACKED;
    }
}
