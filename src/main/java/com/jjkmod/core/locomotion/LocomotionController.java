package com.jjkmod.core.locomotion;

import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.gesture.GestureEvent;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;

import java.util.List;

/**
 * Gesture locomotion (spec section 2):
 * walk/sprint by moving an off-hand pinch relative to the anchor where the pinch began; snap or smooth turn from a
 * main-hand ring pinch; jump from an upward open-palm lift; physical crouch with an accessible toggle.
 *
 * <p>Safety rules: tracking loss stops all movement immediately; while suspended (e.g. a combat sign is being
 * formed) no movement is produced and the walk anchor is discarded so movement never resumes with a lurch.
 */
public final class LocomotionController {
    public static final String WALK = "jjkmod:walk";
    public static final String TURN = "jjkmod:turn";
    public static final String JUMP = "jjkmod:jump";

    /** Pinch displacement (metres at reference body scale) below which no movement is produced. */
    public static final double DEADZONE = 0.03;
    /** Displacement giving full walking speed. */
    public static final double FULL_WALK = 0.09;
    /** Displacement beyond which the player sprints ("farther = sprint"). */
    public static final double SPRINT = 0.16;
    /** Lateral wrist speed (m/s) that counts as a snap-turn flick. */
    public static final double FLICK_SPEED = 0.6;
    /** Lateral speed below which a flick is considered finished (re-arms the next snap). */
    public static final double FLICK_RESET_SPEED = 0.2;
    /** Smooth-turn displacement giving full turn speed. */
    public static final double SMOOTH_FULL = 0.10;

    private CalibrationProfile profile;
    private Vec3d walkAnchor;
    private Vec3d turnAnchor;
    private boolean flickLatched;
    private boolean suspended;
    private boolean crouchToggled;
    private boolean jumpPending;

    public LocomotionController(CalibrationProfile profile) {
        this.profile = profile;
    }

    public void setProfile(CalibrationProfile p) { profile = p; }

    /** Suspend movement while a conflicting (combat) gesture is in progress. Flight hover is a later phase. */
    public void setSuspended(boolean s) {
        if (s && !suspended) stopAll();
        suspended = s;
    }

    public boolean isSuspended() { return suspended; }

    /** Accessible alternative to physical crouching (menu / keybind / seated players). */
    public void toggleCrouch() { crouchToggled = !crouchToggled; }
    public boolean crouchToggled() { return crouchToggled; }

    /** Immediately stops all locomotion and forgets anchors. */
    public void stopAll() {
        walkAnchor = null;
        turnAnchor = null;
        flickLatched = false;
        jumpPending = false;
    }

    /**
     * @param frame           current raw input frame
     * @param events          recognizer output for this tick
     * @param trackingLost    the recognizer reported tracking loss this tick
     */
    public MoveIntent update(InputFrame frame, List<GestureEvent> events, boolean trackingLost) {
        if (trackingLost) stopAll();

        double forward = 0, strafe = 0, turn = 0;
        boolean sprint = false;

        for (GestureEvent e : events) {
            switch (e.kind()) {
                case STARTED -> {
                    if (e.is(WALK)) walkAnchor = e.frame().hand(e.hand()).position();
                    if (e.is(TURN)) { turnAnchor = e.frame().hand(e.hand()).position(); flickLatched = false; }
                }
                case ENDED, CANCELLED_TRACKING_LOST -> {
                    if (e.is(WALK)) walkAnchor = null;
                    if (e.is(TURN)) { turnAnchor = null; flickLatched = false; }
                }
                case TRIGGERED -> {
                    if (e.is(JUMP) && !suspended) jumpPending = true;
                }
                case ACTIVE -> { }
            }
        }

        double scale = profile.bodyScale();
        if (!suspended) {
            for (GestureEvent e : events) {
                if (e.kind() != GestureEvent.Kind.ACTIVE) continue;
                Vec3d handPos = e.frame().hand(e.hand()).position();
                if (e.is(WALK) && walkAnchor != null) {
                    Vec3d d = handPos.sub(walkAnchor).horizontal();
                    double mag = d.length();
                    if (mag >= DEADZONE * scale) {
                        double speed = Math.min(1.0, (mag - DEADZONE * scale) / ((FULL_WALK - DEADZONE) * scale));
                        Vec3d dir = d.normalize();
                        forward = dir.dot(frame.headForward()) * speed;
                        strafe = dir.dot(frame.headRight()) * speed;
                        sprint = mag >= SPRINT * scale && forward > 0.5;
                    }
                }
                if (e.is(TURN) && turnAnchor != null) {
                    if (profile.turnMode == CalibrationProfile.TurnMode.SNAP) {
                        double lateral = e.frame().hand(e.hand()).velocity().dot(frame.headRight());
                        if (!flickLatched && Math.abs(lateral) >= FLICK_SPEED) {
                            turn = Math.signum(lateral) * profile.snapTurnDegrees;
                            flickLatched = true;
                        } else if (flickLatched && Math.abs(lateral) < FLICK_RESET_SPEED) {
                            flickLatched = false;
                        }
                    } else {
                        double lateral = handPos.sub(turnAnchor).dot(frame.headRight());
                        if (Math.abs(lateral) >= DEADZONE * scale) {
                            double t = Math.min(1.0, (Math.abs(lateral) - DEADZONE * scale) / ((SMOOTH_FULL - DEADZONE) * scale));
                            turn = Math.signum(lateral) * t * profile.smoothTurnDegreesPerTick;
                        }
                    }
                }
            }
        }

        boolean jump = jumpPending && !suspended;
        jumpPending = false;

        // Physical crouch: head well below the calibrated standing eye height. Disabled when seated
        // (seated players use the accessible crouch toggle instead).
        boolean physicalCrouch = !profile.seated
                && frame.headPosition().y() < profile.eyeHeight * (1.0 - profile.crouchDropFraction);
        boolean crouch = crouchToggled || physicalCrouch;

        if (trackingLost || suspended) {
            return new MoveIntent(0, 0, false, false, crouch, 0);
        }
        return new MoveIntent(clamp(forward), clamp(strafe), sprint, jump, crouch, turn);
    }

    private static double clamp(double v) {
        return Math.max(-1, Math.min(1, v));
    }
}
