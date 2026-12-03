package com.jjkmod.core.gesture;

import com.jjkmod.core.Poses;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Hand-tracking use/attack (user request: "I need a way to place blocks and interact"), D-079. */
class InteractGestureTest {
    static final Set<String> LIVE = Set.of("movement", "system", "energy", "technique", "trait", "interact");

    private static List<String> started(HandFrame left, HandFrame right, int ticks) {
        CalibrationProfile p = new CalibrationProfile();
        p.dominantHand = HandSide.RIGHT;
        GestureRecognizer r = new GestureRecognizer(GestureRegistry.loadDefault(), p);
        List<String> out = new ArrayList<>();
        for (int t = 0; t < ticks; t++) {
            InputFrame f = Poses.frame(t, Poses.HEAD, left, right);
            for (GestureEvent e : r.update(f, LIVE)) {
                if (e.kind() == GestureEvent.Kind.STARTED || e.kind() == GestureEvent.Kind.TRIGGERED) out.add(e.gesture().id());
            }
        }
        return out;
    }

    private static HandFrame idle(boolean left) {
        return Poses.resting(left ? Poses.LEFT_SIDE : Poses.RIGHT_SIDE, left);
    }

    @Test
    void dominantIndexPinchUsesItems() {
        HandFrame pinch = Poses.pinch(Finger.INDEX, new Vec3d(-0.15, 1.2, 0.35));
        assertEquals(List.of("jjkmod:use_item"), started(idle(true), pinch, 6));
    }

    @Test
    void pinchingLowToPlaceAtYourFeetStillWorks() {
        HandFrame low = Poses.pinch(Finger.INDEX, new Vec3d(-0.2, 0.7, 0.3));
        assertEquals(List.of("jjkmod:use_item"), started(idle(true), low, 6));
    }

    @Test
    void fistHeldOutInFrontAttacks() {
        HandFrame fist = HandFrame.builder().position(new Vec3d(-0.1, 1.35, 0.55)).allCurls(0.95).allPinches(0.1)
                .palmNormal(new Vec3d(-1, 0, 0)).build();
        assertEquals(List.of("jjkmod:attack"), started(idle(true), fist, 6));
    }

    @Test
    void aPinchAtTheMouthIsStillFingerExtractionNotUse() {
        HandFrame mouthPinch = Poses.pinch(Finger.INDEX, Poses.MOUTH).toBuilder().velocity(new Vec3d(0, 0, 1.0)).build();
        List<String> s = started(idle(true), mouthPinch, 6);
        assertTrue(s.contains("jjkmod:finger_extraction"), "extraction should fire: " + s);
        assertFalse(s.contains("jjkmod:use_item"), "the looser use gesture must yield: " + s);
    }

    @Test
    void offHandPinchAtTheWaistIsStillWalking() {
        HandFrame walk = Poses.pinch(Finger.INDEX, Poses.LEFT_WAIST);
        List<String> s = started(walk, idle(false), 6);
        assertTrue(s.contains("jjkmod:walk"), "walk: " + s);
        assertFalse(s.contains("jjkmod:use_item"), "use is bound to the dominant hand: " + s);
    }
}
