package com.jjkmod.core.gesture;

import com.google.gson.JsonParser;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.jjkmod.core.Poses.*;
import static org.junit.jupiter.api.Assertions.*;

class GestureRecognizerTest {
    private CalibrationProfile profile;
    private GestureRecognizer rec;
    private long tick;

    @BeforeEach
    void setUp() {
        profile = new CalibrationProfile();
        rec = new GestureRecognizer(GestureRegistry.loadDefault(), profile);
        tick = 0;
    }

    private List<GestureEvent> step(HandFrame left, HandFrame right) {
        return rec.update(frame(tick++, left, right), null);
    }

    private List<GestureEvent> run(int ticks, HandFrame left, HandFrame right) {
        List<GestureEvent> all = new ArrayList<>();
        for (int i = 0; i < ticks; i++) all.addAll(step(left, right));
        return all;
    }

    private static long count(List<GestureEvent> evs, String id, GestureEvent.Kind kind) {
        return evs.stream().filter(e -> e.is(id) && e.kind() == kind).count();
    }

    @Test
    void walkRequiresDeliberateHold() {
        HandFrame pinch = pinch(Finger.INDEX, LEFT_WAIST);
        assertTrue(step(pinch, resting(RIGHT_SIDE, false)).isEmpty());
        assertTrue(step(pinch, resting(RIGHT_SIDE, false)).isEmpty());
        List<GestureEvent> third = step(pinch, resting(RIGHT_SIDE, false));
        assertEquals(1, count(third, "jjkmod:walk", GestureEvent.Kind.STARTED));
        assertEquals(HandSide.LEFT, third.get(0).hand());
    }

    @Test
    void restingHandsNeverTriggerAnything() {
        List<GestureEvent> evs = run(400, resting(LEFT_SIDE, true), resting(RIGHT_SIDE, false));
        assertEquals(List.of(), evs);
    }

    @Test
    void halfBentFingersAreAmbiguousAndDoNothing() {
        HandFrame almostMenu = HandFrame.builder().position(RIGHT_WAIST).allCurls(0.1).curl(Finger.PINKY, 0.5)
                .allPinches(0.1).build();
        assertEquals(List.of(), run(60, resting(LEFT_SIDE, true), almostMenu));
    }

    @Test
    void emergencyMenuFiresOnceAfterHalfSecondThenNeedsRelease() {
        HandFrame menu = pinkyCurled(new Vec3d(-0.2, 1.3, 0.35));
        List<GestureEvent> first9 = run(9, resting(LEFT_SIDE, true), menu);
        assertEquals(0, count(first9, "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));
        List<GestureEvent> tenth = step(resting(LEFT_SIDE, true), menu);
        assertEquals(1, count(tenth, "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));

        // Keep holding: no repeat.
        assertEquals(0, count(run(60, resting(LEFT_SIDE, true), menu), "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));

        // Brief release is not enough to re-arm (rearmTicks = 10).
        run(5, resting(LEFT_SIDE, true), resting(RIGHT_SIDE, false));
        assertEquals(0, count(run(20, resting(LEFT_SIDE, true), menu), "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));

        // Full release re-arms; a new deliberate hold fires again.
        run(10, resting(LEFT_SIDE, true), resting(RIGHT_SIDE, false));
        assertEquals(1, count(run(10, resting(LEFT_SIDE, true), menu), "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));
    }

    @Test
    void emergencyMenuWorksWithEitherHand() {
        HandFrame menu = pinkyCurled(new Vec3d(0.2, 1.3, 0.35));
        List<GestureEvent> evs = run(10, menu, resting(RIGHT_SIDE, false));
        assertEquals(1, count(evs, "jjkmod:emergency_menu", GestureEvent.Kind.TRIGGERED));
        assertEquals(HandSide.LEFT, evs.get(evs.size() - 1).hand());
    }

    @Test
    void lowConfidenceHandsAreIgnored() {
        HandFrame weak = pinch(Finger.INDEX, LEFT_WAIST).toBuilder().confidence(0.3).build();
        assertEquals(List.of(), run(20, weak, resting(RIGHT_SIDE, false)));
    }

    @Test
    void trackingLossCancelsImmediately() {
        run(5, pinch(Finger.INDEX, LEFT_WAIST), resting(RIGHT_SIDE, false));
        assertTrue(rec.isActive("jjkmod:walk"));
        List<GestureEvent> lost = step(untracked(), resting(RIGHT_SIDE, false));
        assertEquals(1, count(lost, "jjkmod:walk", GestureEvent.Kind.CANCELLED_TRACKING_LOST));
        assertTrue(rec.trackingLostThisTick());
        assertFalse(rec.isActive("jjkmod:walk"));
    }

    @Test
    void confidenceDropCountsAsTrackingLoss() {
        run(5, pinch(Finger.INDEX, LEFT_WAIST), resting(RIGHT_SIDE, false));
        HandFrame weak = pinch(Finger.INDEX, LEFT_WAIST).toBuilder().confidence(0.2).build();
        List<GestureEvent> evs = step(weak, resting(RIGHT_SIDE, false));
        assertEquals(1, count(evs, "jjkmod:walk", GestureEvent.Kind.CANCELLED_TRACKING_LOST));
    }

    @Test
    void releaseEndsAfterGracePeriod() {
        run(5, pinch(Finger.INDEX, LEFT_WAIST), resting(RIGHT_SIDE, false));
        HandFrame open = HandFrame.builder().position(LEFT_WAIST).allCurls(0.5).allPinches(0.1).build();
        // graceTicks = 2: two ticks of coasting, ended on the third.
        assertEquals(0, count(run(2, open, resting(RIGHT_SIDE, false)), "jjkmod:walk", GestureEvent.Kind.ENDED));
        assertEquals(1, count(step(open, resting(RIGHT_SIDE, false)), "jjkmod:walk", GestureEvent.Kind.ENDED));
    }

    @Test
    void leftHandedPlayersMirrorLocomotion() {
        profile.dominantHand = HandSide.LEFT;
        // Walk is an off-hand gesture: for a left-handed player that's the right hand.
        assertEquals(0, count(run(5, pinch(Finger.INDEX, LEFT_WAIST), resting(RIGHT_SIDE, false)),
                "jjkmod:walk", GestureEvent.Kind.STARTED));
        rec.reset(frame(tick, untracked(), untracked()));
        assertEquals(1, count(run(5, resting(LEFT_SIDE, true), pinch(Finger.INDEX, RIGHT_WAIST)),
                "jjkmod:walk", GestureEvent.Kind.STARTED));
    }

    @Test
    void jumpNeedsUpwardLiftNotJustOpenPalm() {
        HandFrame stillPalm = openPalmUp(RIGHT_WAIST);
        assertEquals(0, count(run(20, resting(LEFT_SIDE, true), stillPalm), "jjkmod:jump", GestureEvent.Kind.TRIGGERED));
        HandFrame lift = stillPalm.toBuilder().velocity(new Vec3d(0, 1.0, 0)).build();
        assertEquals(1, count(step(resting(LEFT_SIDE, true), lift), "jjkmod:jump", GestureEvent.Kind.TRIGGERED));
    }

    @Test
    void bothPalmsUpStillIsFocusedRechargeNotJump() {
        List<GestureEvent> evs = run(12, openPalmUp(LEFT_WAIST), openPalmUp(RIGHT_WAIST));
        assertEquals(1, count(evs, "jjkmod:focused_recharge", GestureEvent.Kind.STARTED));
        assertEquals(0, count(evs, "jjkmod:jump", GestureEvent.Kind.TRIGGERED));
    }

    @Test
    void walkAndTurnCanRunTogetherOnDifferentHands() {
        List<GestureEvent> evs = run(4, pinch(Finger.INDEX, LEFT_WAIST), pinch(Finger.RING, RIGHT_WAIST));
        assertEquals(1, count(evs, "jjkmod:walk", GestureEvent.Kind.STARTED));
        assertEquals(1, count(evs, "jjkmod:turn", GestureEvent.Kind.STARTED));
    }

    @Test
    void pinchOutsideWaistZoneIsIgnored() {
        HandFrame highPinch = pinch(Finger.INDEX, new Vec3d(0.15, 1.3, 0.3));
        assertEquals(0, count(run(10, highPinch, resting(RIGHT_SIDE, false)), "jjkmod:walk", GestureEvent.Kind.STARTED));
    }

    @Test
    void disabledCategoryProducesNothingAndEndsActiveGesture() {
        HandFrame p = pinch(Finger.INDEX, LEFT_WAIST);
        List<GestureEvent> none = new ArrayList<>();
        for (int i = 0; i < 5; i++) none.addAll(rec.update(frame(tick++, p, resting(RIGHT_SIDE, false)), Set.of("system")));
        assertEquals(List.of(), none);

        run(5, p, resting(RIGHT_SIDE, false));
        assertTrue(rec.isActive("jjkmod:walk"));
        List<GestureEvent> evs = rec.update(frame(tick++, p, resting(RIGHT_SIDE, false)), Set.of("system"));
        assertEquals(1, count(evs, "jjkmod:walk", GestureEvent.Kind.ENDED));
    }

    @Test
    void runtimeAmbiguityBlocksBothGestures() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(GestureRegistry.parse(JsonParser.parseString(
                "{\"id\":\"t:a\",\"holdTicks\":2,\"hands\":{\"main\":{\"pinch\":\"index\"}}}").getAsJsonObject()));
        reg.register(GestureRegistry.parse(JsonParser.parseString(
                "{\"id\":\"t:b\",\"holdTicks\":2,\"hands\":{\"main\":{\"zone\":\"waist\"}}}").getAsJsonObject()));
        GestureRecognizer r = new GestureRecognizer(reg, profile);
        List<GestureEvent> evs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            evs.addAll(r.update(frame(i, resting(LEFT_SIDE, true), pinch(Finger.INDEX, RIGHT_WAIST)), null));
        }
        assertEquals(List.of(), evs);
    }

    @Test
    void calibrationNormalizationAffectsRecognition() {
        // This player's sensor never reports curls below 0.3 even with an open hand.
        HandFrame rawOpen = openPalmUp(RIGHT_WAIST).toBuilder().allCurls(0.4).velocity(new Vec3d(0, 1, 0)).build();
        assertEquals(0, count(step(resting(LEFT_SIDE, true), rawOpen), "jjkmod:jump", GestureEvent.Kind.TRIGGERED));
        for (int i = 0; i < 5; i++) {
            profile.openCurl[HandSide.RIGHT.ordinal()][i] = 0.35;
            profile.fistCurl[HandSide.RIGHT.ordinal()][i] = 0.95;
        }
        step(resting(LEFT_SIDE, true), resting(RIGHT_SIDE, false)); // release to re-arm
        assertEquals(1, count(step(resting(LEFT_SIDE, true), rawOpen), "jjkmod:jump", GestureEvent.Kind.TRIGGERED));
    }

    @Test
    void seatedSmallerBodyStillReachesWaistZone() {
        profile.seated = true;
        profile.eyeHeight = 1.15;
        profile.reach = 0.65;
        Vec3d head = new Vec3d(0, 1.15, 0);
        HandFrame p = pinch(Finger.INDEX, new Vec3d(0.15, 1.15 - 0.7, 0.25));
        List<GestureEvent> evs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            evs.addAll(rec.update(new InputFrame(tick++, head, 0, p, resting(RIGHT_SIDE, false)), null));
        }
        assertEquals(1, count(evs, "jjkmod:walk", GestureEvent.Kind.STARTED));
    }
}
