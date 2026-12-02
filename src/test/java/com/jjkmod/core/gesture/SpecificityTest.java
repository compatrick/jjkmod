package com.jjkmod.core.gesture;

import com.google.gson.JsonParser;
import com.jjkmod.core.Poses;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression for the user report "almost all hand signs do something else and don't work": a precise sign that also
 * satisfied a looser gesture used to block both (nothing fired), and a slightly-off sign fired the looser one instead.
 */
class SpecificityTest {

    private static GestureDefinition g(String json) {
        return GestureRegistry.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    /** A loose always-on gesture: index extended anywhere. */
    static final String LOOSE = "{\"id\":\"t:loose\",\"category\":\"system\",\"type\":\"hold\",\"holdTicks\":3,\"rearmTicks\":5,"
            + "\"hands\":{\"main\":{\"fingers\":{\"index\":\"extended\"}}}}";
    /** A precise innate sign: point (thumb, middle, ring, pinky curled) in front. */
    static final String PRECISE = "{\"id\":\"t:precise\",\"category\":\"innate:x\",\"type\":\"hold\",\"holdTicks\":3,\"rearmTicks\":5,"
            + "\"hands\":{\"main\":{\"fingers\":{\"thumb\":\"curled\",\"index\":\"extended\",\"middle\":\"curled\",\"ring\":\"curled\",\"pinky\":\"curled\"},\"zone\":\"front\"}}}";

    private static List<String> run(GestureRegistry reg, HandFrame right, int ticks) {
        return run(reg, right, ticks, HandSide.RIGHT);
    }

    private static List<String> run(GestureRegistry reg, HandFrame right, int ticks, HandSide dominant) {
        CalibrationProfile p = new CalibrationProfile();
        p.dominantHand = dominant;
        GestureRecognizer r = new GestureRecognizer(reg, p);
        List<String> fired = new ArrayList<>();
        for (int t = 0; t < ticks; t++) {
            InputFrame f = Poses.frame(t, Poses.HEAD, HandFrame.UNTRACKED, right);
            for (GestureEvent e : r.update(f, null)) if (e.kind() == GestureEvent.Kind.TRIGGERED) fired.add(e.gesture().id());
        }
        return fired;
    }

    private static HandFrame point(double thumbRaw) {
        return HandFrame.builder().position(new com.jjkmod.core.math.Vec3d(-0.15, 1.35, 0.6)).allPinches(0.1)
                .curl(Finger.THUMB, thumbRaw).curl(Finger.INDEX, 0.05).curl(Finger.MIDDLE, 0.95)
                .curl(Finger.RING, 0.95).curl(Finger.PINKY, 0.95).palmNormal(new com.jjkmod.core.math.Vec3d(-1, 0, 0)).build();
    }

    @Test
    void preciseSignBeatsALooserGestureOnTheSameHand() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(g(LOOSE));
        reg.register(g(PRECISE));
        assertTrue(reg.get("t:precise").orElseThrow().specificity() > reg.get("t:loose").orElseThrow().specificity());
        List<String> fired = run(reg, point(0.95), 6);
        assertEquals(List.of("t:precise"), fired, "the precise sign should fire, and only it");
    }

    @Test
    void opticalThumbCurlCountsAsCurledWithTheUncalibratedDefault() {
        // Optical hand tracking reports a tucked thumb around 0.45-0.6: with the 0.6 default thumb range, it's "curled".
        GestureRegistry reg = new GestureRegistry();
        reg.register(g(LOOSE));
        reg.register(g(PRECISE));
        assertEquals(List.of("t:precise"), run(reg, point(0.45), 6));
    }

    @Test
    void equallySpecificSignsStillBlockEachOther() {
        GestureRegistry reg = new GestureRegistry();
        reg.register(g(PRECISE));
        reg.register(g(PRECISE.replace("t:precise", "t:twin")));
        assertTrue(run(reg, point(0.95), 8).isEmpty(), "a truly ambiguous pose must activate nothing");
    }

    @Test
    void signsWorkWithTheNonDominantHand() {
        // Regression (user report): calibration stored "left-handed", so right-hand signs were silently ignored.
        GestureRegistry reg = new GestureRegistry();
        reg.register(g(PRECISE));
        assertEquals(List.of("t:precise"), run(reg, point(0.95), 6, HandSide.LEFT));
    }
}
