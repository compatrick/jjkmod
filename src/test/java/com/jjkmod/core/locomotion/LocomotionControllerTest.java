package com.jjkmod.core.locomotion;

import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.gesture.GestureEvent;
import com.jjkmod.core.gesture.GestureRecognizer;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.jjkmod.core.Poses.*;
import static org.junit.jupiter.api.Assertions.*;

class LocomotionControllerTest {
    private CalibrationProfile profile;
    private GestureRecognizer rec;
    private LocomotionController loco;
    private long tick;

    @BeforeEach
    void setUp() {
        profile = new CalibrationProfile();
        rec = new GestureRecognizer(GestureRegistry.loadDefault(), profile);
        loco = new LocomotionController(profile);
        tick = 0;
    }

    private MoveIntent step(Vec3d head, HandFrame left, HandFrame right) {
        InputFrame f = frame(tick++, head, left, right);
        List<GestureEvent> evs = rec.update(f, null);
        return loco.update(f, evs, rec.trackingLostThisTick());
    }

    private MoveIntent step(HandFrame left, HandFrame right) {
        return step(HEAD, left, right);
    }

    private MoveIntent run(int n, HandFrame left, HandFrame right) {
        MoveIntent last = MoveIntent.NONE;
        for (int i = 0; i < n; i++) last = step(left, right);
        return last;
    }

    private HandFrame rest() { return resting(RIGHT_SIDE, false); }

    @Test
    void movingPinchForwardWalksThenSprints() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        MoveIntent walk = run(2, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.07))), rest());
        assertTrue(walk.forward() > 0.3 && walk.forward() < 1.0, "partial walk speed, was " + walk.forward());
        assertFalse(walk.sprint());
        assertEquals(0, walk.strafeRight(), 1e-6);

        MoveIntent sprint = run(2, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.2))), rest());
        assertEquals(1.0, sprint.forward(), 1e-6);
        assertTrue(sprint.sprint());
    }

    @Test
    void anchorIsWherePinchStartedNotAFixedPoint() {
        Vec3d start = LEFT_WAIST.add(new Vec3d(0, 0, 0.1));
        assertFalse(run(5, pinch(Finger.INDEX, start), rest()).isMoving());
    }

    @Test
    void sidewaysPinchStrafes() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        MoveIntent m = run(2, pinch(Finger.INDEX, LEFT_WAIST.add(RIGHT.scale(0.12))), rest());
        assertTrue(m.strafeRight() > 0.9);
        assertEquals(0, m.forward(), 1e-6);
        assertFalse(m.sprint(), "sprinting sideways is not allowed");
    }

    @Test
    void smallJitterInsideDeadzoneDoesNotMove() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        assertFalse(run(5, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.02))), rest()).isMoving());
    }

    @Test
    void releasingPinchStops() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        assertTrue(run(2, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.1))), rest()).isMoving());
        HandFrame released = HandFrame.builder().position(LEFT_WAIST.add(FORWARD.scale(0.1))).allCurls(0.5).allPinches(0.1).build();
        MoveIntent m = run(3, released, rest());
        assertFalse(m.isMoving());
    }

    @Test
    void trackingLossStopsInstantlyAndRequiresFreshPinch() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        assertTrue(run(2, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.15))), rest()).isMoving());

        MoveIntent lost = step(untracked(), rest());
        assertFalse(lost.isMoving());
        assertFalse(lost.sprint());

        // Tracking returns with the hand still displaced: must not lurch forward; the new pinch re-anchors here.
        for (int i = 0; i < 10; i++) {
            assertFalse(step(pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.15))), rest()).isMoving(),
                    "tick " + i + " after reacquire");
        }
    }

    @Test
    void snapTurnFiresOncePerFlick() {
        profile.turnMode = CalibrationProfile.TurnMode.SNAP;
        run(4, resting(LEFT_SIDE, true), pinch(Finger.RING, RIGHT_WAIST));
        HandFrame flick = pinch(Finger.RING, RIGHT_WAIST).toBuilder().velocity(RIGHT.scale(1.0)).build();
        assertEquals(45.0, step(resting(LEFT_SIDE, true), flick).turnDegrees(), 1e-6);
        assertEquals(0.0, step(resting(LEFT_SIDE, true), flick).turnDegrees(), 1e-6, "no repeat while flick continues");
        step(resting(LEFT_SIDE, true), pinch(Finger.RING, RIGHT_WAIST)); // wrist slows down
        HandFrame flickLeft = pinch(Finger.RING, RIGHT_WAIST).toBuilder().velocity(RIGHT.scale(-1.0)).build();
        assertEquals(-45.0, step(resting(LEFT_SIDE, true), flickLeft).turnDegrees(), 1e-6);
    }

    @Test
    void snapAngleIsConfigurable() {
        profile.snapTurnDegrees = 30;
        run(4, resting(LEFT_SIDE, true), pinch(Finger.RING, RIGHT_WAIST));
        HandFrame flick = pinch(Finger.RING, RIGHT_WAIST).toBuilder().velocity(RIGHT.scale(1.0)).build();
        assertEquals(30.0, step(resting(LEFT_SIDE, true), flick).turnDegrees(), 1e-6);
    }

    @Test
    void smoothTurnFollowsDisplacement() {
        profile.turnMode = CalibrationProfile.TurnMode.SMOOTH;
        run(4, resting(LEFT_SIDE, true), pinch(Finger.RING, RIGHT_WAIST));
        MoveIntent m = run(2, resting(LEFT_SIDE, true), pinch(Finger.RING, RIGHT_WAIST.add(RIGHT.scale(0.15))));
        assertEquals(profile.smoothTurnDegreesPerTick, m.turnDegrees(), 1e-6);
    }

    @Test
    void jumpIsSingleTick() {
        HandFrame lift = openPalmUp(RIGHT_WAIST).toBuilder().velocity(new Vec3d(0, 1, 0)).build();
        assertTrue(step(resting(LEFT_SIDE, true), lift).jump());
        assertFalse(step(resting(LEFT_SIDE, true), lift).jump());
    }

    @Test
    void suspensionBlocksMovementAndForgetsAnchor() {
        run(4, pinch(Finger.INDEX, LEFT_WAIST), rest());
        loco.setSuspended(true);
        assertFalse(run(3, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.15))), rest()).isMoving());
        loco.setSuspended(false);
        // Pinch still held and displaced, but the anchor was discarded: no lurch.
        assertFalse(run(3, pinch(Finger.INDEX, LEFT_WAIST.add(FORWARD.scale(0.15))), rest()).isMoving());
    }

    @Test
    void physicalCrouchAndAccessibleToggle() {
        assertTrue(step(new Vec3d(0, 1.1, 0), resting(LEFT_SIDE, true), rest()).crouch());
        assertFalse(step(HEAD, resting(LEFT_SIDE, true), rest()).crouch());

        profile.seated = true;
        assertFalse(step(new Vec3d(0, 1.1, 0), resting(LEFT_SIDE, true), rest()).crouch(),
                "seated players don't crouch by sitting");
        loco.toggleCrouch();
        assertTrue(step(HEAD, resting(LEFT_SIDE, true), rest()).crouch());
        loco.toggleCrouch();
        assertFalse(step(HEAD, resting(LEFT_SIDE, true), rest()).crouch());
    }

    @Test
    void restingProducesNoIntent() {
        for (int i = 0; i < 200; i++) assertTrue(step(resting(LEFT_SIDE, true), rest()).isIdle());
    }

    @Test
    void walkingWorksAtAnyHeadYaw() {
        double yaw = 90; // facing -X
        Vec3d fwd = Vec3d.forwardFromYaw(yaw);
        Vec3d right = Vec3d.rightFromYaw(yaw);
        Vec3d offWaist = HEAD.add(new Vec3d(0, -0.75, 0)).add(fwd.scale(0.2)).add(right.scale(-0.15));
        MoveIntent m = MoveIntent.NONE;
        for (int i = 0; i < 6; i++) {
            Vec3d pos = i < 4 ? offWaist : offWaist.add(fwd.scale(0.1));
            InputFrame f = new InputFrame(tick++, HEAD, yaw, pinch(Finger.INDEX, pos), rest());
            m = loco.update(f, rec.update(f, null), rec.trackingLostThisTick());
        }
        assertTrue(m.forward() > 0.9, "forward relative to head, was " + m.forward());
    }
}
