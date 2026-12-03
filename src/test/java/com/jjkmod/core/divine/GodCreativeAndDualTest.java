package com.jjkmod.core.divine;

import com.google.gson.JsonParser;
import com.jjkmod.core.Poses;
import com.jjkmod.core.ability.AbilityRoster;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.ability.Forms;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.gesture.GestureEvent;
import com.jjkmod.core.gesture.GestureRecognizer;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandRole;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.math.Vec3d;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.SpinConfig;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** User requests: God progress in Creative (lost on leaving it), and God with an innate in each hand. */
class GodCreativeAndDualTest {
    static final InnateRoster I = InnateRoster.defaults();
    static final TechniqueRoster T = TechniqueRoster.defaults();

    static ProgressionData creativeComplete() {
        ProgressionData d = new ProgressionData();
        for (Innate i : I.all()) if (!i.id().equals(GodRules.GOD)) d.creativeOwned.add(i.id());
        for (Technique t : T.available()) d.creativeLearned.add(t.id());
        d.creativeFingers = 20;
        return d;
    }

    @Test
    void creativeProgressCountsInCreativeOnly() {
        ProgressionData d = creativeComplete();
        assertTrue(GodRules.progress(d, I, T, true).complete());
        assertFalse(GodRules.progress(d, I, T, false).complete(), "never counts as legitimate progress");
        assertFalse(GodRules.checkUnlock(d, I, T), "the legitimate unlock ignores Creative progress");
        assertTrue(GodRules.checkCreativeUnlock(d, I, T));
        assertTrue(d.creativeOwned.contains(GodRules.GOD));
        assertFalse(d.owned.contains(GodRules.GOD));
        assertFalse(GodRules.checkCreativeUnlock(d, I, T), "only once");
    }

    @Test
    void creativeProgressAddsToLegitimateProgress() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:limitless");
        d.creativeOwned.add("jjkmod:shrine");
        assertEquals(2, GodRules.progress(d, I, T, true).innatesOwned());
        assertEquals(1, GodRules.progress(d, I, T, false).innatesOwned());
    }

    @Test
    void leavingCreativeWipesAllCreativeProgress() {
        ProgressionService svc = new ProgressionService(I, SpinConfig.defaults());
        ProgressionData d = creativeComplete();
        d.owned.add("jjkmod:limitless");
        d.learned.add("jjkmod:reverse_cursed_technique");
        d.fingers = 3;
        GodRules.checkCreativeUnlock(d, I, T);
        d.creativeEquipped = GodRules.GOD;
        d.godChannelOff = "jjkmod:shrine";
        svc.onLeaveCreative(d);
        assertTrue(d.creativeOwned.isEmpty());
        assertTrue(d.creativeLearned.isEmpty());
        assertEquals(0, d.creativeFingers);
        assertNull(d.creativeEquipped);
        assertNull(d.godChannelOff);
        assertTrue(d.owned.contains("jjkmod:limitless") && d.learned.contains("jjkmod:reverse_cursed_technique") && d.fingers == 3,
                "Survival progress is untouched");
    }

    @Test
    void godChannelsTwoInnates() {
        AbilityService svc = new AbilityService(AbilityRoster.defaults(), Forms.defaults(), I);
        ProgressionData d = new ProgressionData();
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        d.godChannel = "jjkmod:limitless";
        d.godChannelOff = "jjkmod:shrine";
        assertEquals(List.of("jjkmod:limitless", "jjkmod:shrine"), List.copyOf(svc.activeInnates(d, false)));
        assertEquals(AbilityService.Check.OK, svc.check(d, "jjkmod:limitless/blue", Mode.CREATIVE, false, 0, false));
        assertEquals(AbilityService.Check.OK, svc.check(d, "jjkmod:shrine/dismantle", Mode.CREATIVE, false, 0, false));
        assertEquals(AbilityService.Check.NOT_ACTIVE, svc.check(d, "jjkmod:ten_shadows/nue", Mode.CREATIVE, false, 0, false));
        ProgressionData notGod = new ProgressionData();
        notGod.owned.add("jjkmod:limitless");
        notGod.equipped = "jjkmod:limitless";
        notGod.godChannelOff = "jjkmod:shrine";
        assertEquals(List.of("jjkmod:limitless"), List.copyOf(svc.activeInnates(notGod, false)), "only God gets a second innate");
    }

    // ------------------------------------------------------------------ an innate in each hand (recognizer)

    static GestureRegistry twoInnates() {
        GestureRegistry reg = new GestureRegistry();
        // The same one-handed shape in both innates: only the bound hand may make each.
        String sign = "\"type\":\"hold\",\"holdTicks\":3,\"rearmTicks\":5,\"hands\":{\"main\":{\"fingers\":{\"index\":\"extended\",\"middle\":\"curled\",\"ring\":\"curled\",\"pinky\":\"curled\"}}}";
        reg.register(GestureRegistry.parse(JsonParser.parseString("{\"id\":\"a:point\",\"category\":\"innate:a\"," + sign + "}").getAsJsonObject()));
        reg.register(GestureRegistry.parse(JsonParser.parseString("{\"id\":\"b:point\",\"category\":\"innate:b\"," + sign + "}").getAsJsonObject()));
        return reg;
    }

    static HandFrame point() {
        return HandFrame.builder().position(new Vec3d(0, 1.3, 0.5)).allCurls(0.95).curl(Finger.INDEX, 0.05).allPinches(0.05).build();
    }

    static List<String> run(HandFrame left, HandFrame right) {
        CalibrationProfile p = new CalibrationProfile();
        p.dominantHand = HandSide.RIGHT;
        GestureRecognizer r = new GestureRecognizer(twoInnates(), p);
        r.setCategoryHands(Map.of("innate:a", HandRole.MAIN, "innate:b", HandRole.OFF));
        List<String> out = new ArrayList<>();
        for (int t = 0; t < 6; t++) {
            for (GestureEvent e : r.update(Poses.frame(t, Poses.HEAD, left, right), java.util.Set.of("innate:a", "innate:b"))) {
                if (e.kind() == GestureEvent.Kind.TRIGGERED) out.add(e.gesture().id());
            }
        }
        return out;
    }

    @Test
    void eachHandCastsItsOwnInnate() {
        HandFrame idleL = Poses.resting(Poses.LEFT_SIDE, true), idleR = Poses.resting(Poses.RIGHT_SIDE, false);
        assertEquals(List.of("a:point"), run(idleL, point()), "dominant (right) hand: first innate");
        assertEquals(List.of("b:point"), run(point(), idleR), "off (left) hand: second innate");
        List<String> both = run(point(), point());
        assertTrue(both.contains("a:point") && both.contains("b:point"), "both hands at once: both innates " + both);
    }

    // ------------------------------------------------------------------ Full God sign (user report: didn't work)

    static List<String> fullGod(double apart) {
        CalibrationProfile p = new CalibrationProfile();
        GestureRecognizer r = new GestureRecognizer(GestureRegistry.full(), p);
        java.util.Set<String> live = java.util.Set.of("movement", "system", "energy", "technique", "trait", "interact", "innate:" + GodRules.GOD);
        HandFrame l = HandFrame.builder().position(new Vec3d(apart / 2, 1.35, 0.45)).allCurls(0.05).allPinches(0.05).build();
        HandFrame rt = HandFrame.builder().position(new Vec3d(-apart / 2, 1.35, 0.45)).allCurls(0.05).allPinches(0.05).build();
        List<String> out = new ArrayList<>();
        for (int t = 0; t < 30; t++) {
            for (GestureEvent e : r.update(Poses.frame(t, Poses.HEAD, l, rt), live)) {
                if (e.kind() == GestureEvent.Kind.TRIGGERED) out.add(e.gesture().id());
            }
        }
        return out;
    }

    @Test
    void fullGodIsBothOpenHandsSpreadWideInFront() {
        assertEquals(List.of("jjkmod:god_of_jujutsu/full_god"), fullGod(0.9), "arms spread wide in front");
        assertFalse(fullGod(0.2).contains("jjkmod:god_of_jujutsu/full_god"), "hands close together isn't the sign");
    }
}
