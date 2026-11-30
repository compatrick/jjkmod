package com.jjkmod.core.locomotion;

/**
 * Movement requested for one tick.
 *
 * @param forward     -1..1 (positive = forward relative to the head)
 * @param strafeRight -1..1 (positive = right)
 * @param sprint      sprint requested
 * @param jump        jump this tick
 * @param crouch      crouch held
 * @param turnDegrees yaw change to apply this tick (positive = turn right)
 */
public record MoveIntent(double forward, double strafeRight, boolean sprint, boolean jump, boolean crouch,
                         double turnDegrees) {
    public static final MoveIntent NONE = new MoveIntent(0, 0, false, false, false, 0);

    public boolean isMoving() {
        return Math.abs(forward) > 1.0e-6 || Math.abs(strafeRight) > 1.0e-6;
    }

    public boolean isIdle() {
        return !isMoving() && !jump && !crouch && Math.abs(turnDegrees) < 1.0e-6;
    }
}
