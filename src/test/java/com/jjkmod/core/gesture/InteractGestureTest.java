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

    /** "OK sign": thumb on index tip, other fingers straight. */
    private static HandFrame ok(Vec3d at) {
        return HandFrame.builder().position(at).allCurls(0.1).curl(Finger.INDEX, 0.5).allPinches(0.05).pinch(Finger.INDEX, 0.95)
                .palmNormal(new Vec3d(-1, 0, 0)).build();
    }

    /** A tight fist; the thumb rests on the index finger, so it also reads as an index pinch. */
    private static HandFrame fist(Vec3d at) {
        return HandFrame.builder().position(at).allCurls(0.95).allPinches(0.05).pinch(Finger.INDEX, 0.9)
                .palmNormal(new Vec3d(-1, 0, 0)).build();
    }

    @Test
    void dominantIndexPinchUsesItems() {
        HandFrame pinch = ok(new Vec3d(-0.15, 1.2, 0.35));
        assertEquals(List.of("jjkmod:use_item"), started(idle(true), pinch, 6));
    }

    @Test
    void pinchingLowToPlaceAtYourFeetStillWorks() {
        HandFrame low = ok(new Vec3d(-0.2, 0.7, 0.3));
        assertEquals(List.of("jjkmod:use_item"), started(idle(true), low, 6));
    }

    @Test
    void fistHeldOutInFrontAttacks() {
        assertEquals(List.of("jjkmod:attack"), started(idle(true), fist(new Vec3d(-0.1, 1.35, 0.55)), 6));
    }

    @Test
    void aPinchAtTheMouthIsStillFingerExtractionNotUse() {
        HandFrame mouthPinch = ok(Poses.MOUTH).toBuilder().velocity(new Vec3d(0, 0, 1.0)).build();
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

    // ---------------------------------------------------------------- regression: place and break confused (user report)

    @Test
    void aFistWithTheThumbOnTheIndexIsBreakNeverPlace() {
        List<String> s = started(idle(true), fist(new Vec3d(-0.1, 1.35, 0.55)), 10);
        assertEquals(List.of("jjkmod:attack"), s);
    }

    @Test
    void aFistAimedAtTheFloorStillBreaks() {
        assertEquals(List.of("jjkmod:attack"), started(idle(true), fist(new Vec3d(-0.15, 0.8, 0.3)), 6));
    }

    @Test
    void halfClosedHandsDoNothing() {
        HandFrame half = HandFrame.builder().position(new Vec3d(-0.1, 1.3, 0.5)).allCurls(0.5).allPinches(0.05)
                .pinch(Finger.INDEX, 0.9).palmNormal(new Vec3d(-1, 0, 0)).build();
        assertEquals(List.of(), started(idle(true), half, 20), "the dead zone between place and break");
    }

    @Test
    void closingTheHandIntoAFistNeverPlacesOnTheWay() {
        CalibrationProfile p = new CalibrationProfile();
        GestureRecognizer r = new GestureRecognizer(GestureRegistry.loadDefault(), p);
        List<String> out = new ArrayList<>();
        double[] curls = {0.1, 0.3, 0.5, 0.7, 0.95, 0.95, 0.95, 0.95, 0.95, 0.95};
        int t = 0;
        for (double cl : curls) {
            HandFrame h = HandFrame.builder().position(new Vec3d(-0.1, 1.35, 0.55)).allCurls(cl).allPinches(0.05)
                    .pinch(Finger.INDEX, 0.9).palmNormal(new Vec3d(-1, 0, 0)).build();
            for (GestureEvent e : r.update(Poses.frame(t++, Poses.HEAD, idle(true), h), LIVE)) {
                if (e.kind() == GestureEvent.Kind.STARTED) out.add(e.gesture().id());
            }
        }
        assertEquals(List.of("jjkmod:attack"), out, "a pinch passed through while closing must not place");
    }
}
