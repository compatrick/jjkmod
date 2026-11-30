package com.jjkmod.core.input;

import com.jjkmod.core.math.Vec3d;

/**
 * Everything the gesture recognizer needs for one game tick.
 *
 * @param tick         monotonically increasing game tick
 * @param headPosition eye position in room space
 * @param headYaw      head yaw in Minecraft convention (degrees, increasing = turning right)
 * @param left         left-hand frame ({@link HandFrame#UNTRACKED} when unavailable)
 * @param right        right-hand frame
 */
public record InputFrame(long tick, Vec3d headPosition, double headYaw, HandFrame left, HandFrame right) {

    public HandFrame hand(HandSide side) {
        return side == HandSide.LEFT ? left : right;
    }

    public HandFrame hand(HandRole role, HandSide dominant) {
        return hand(role.side(dominant));
    }

    /** Unit horizontal vector the head faces. */
    public Vec3d headForward() { return Vec3d.forwardFromYaw(headYaw); }
    /** Unit horizontal vector to the head's right. */
    public Vec3d headRight() { return Vec3d.rightFromYaw(headYaw); }

    public InputFrame withHands(HandFrame newLeft, HandFrame newRight) {
        return new InputFrame(tick, headPosition, headYaw, newLeft, newRight);
    }
}
