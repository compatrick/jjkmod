package com.jjkmod.core.vessel;

import com.jjkmod.core.ability.AbilityRoster;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.ability.Forms;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.core.vessel.VesselRules.Outcome;
import com.jjkmod.core.vessel.VesselRules.Rejection;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VesselTest {
    static final Rng LUCKY = () -> 0.0, UNLUCKY = () -> 0.999;

    @Test
    void specDefaults() {
        assertEquals(100, VesselRules.defaultChancePercent(Mode.CREATIVE));
        assertEquals(50, VesselRules.defaultChancePercent(Mode.SURVIVAL));
        assertEquals(50, VesselRules.defaultChancePercent(Mode.HARDCORE));
        assertEquals(100, VesselRules.countdownTicks(Mode.SURVIVAL), "5 s");
        assertEquals(60, VesselRules.countdownTicks(Mode.HARDCORE), "3 s");
        assertEquals(200, VesselRules.countdownTicks(Mode.CREATIVE), "10 s");
    }

    @Test
    void firstAcceptanceUnlocksVesselWithOneFingerAndKeepsOtherInnates() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");
        d.equipped = "jjkmod:cloning";
        assertEquals(Outcome.ACCEPTED, VesselRules.consume(d, Mode.SURVIVAL, 0, 50, false, LUCKY));
        assertTrue(d.owned.contains(VesselRules.VESSEL));
        assertTrue(d.owned.contains("jjkmod:cloning"), "previously owned innates are preserved");
        assertEquals("jjkmod:cloning", d.equipped, "doesn't force-switch your innate");
        assertEquals(1, d.fingers);
        assertEquals(VesselRules.FINGER_CAPACITY, d.earnedCapacity);
    }

    @Test
    void fingersCountUpToTwentyThenOverload() {
        ProgressionData d = new ProgressionData();
        VesselRules.consume(d, Mode.SURVIVAL, 0, 100, false, LUCKY);
        for (int i = 2; i <= 20; i++) assertEquals(Outcome.FINGER_ADDED, VesselRules.consume(d, Mode.SURVIVAL, i, 50, true, UNLUCKY),
                "after the first, fingers never roll again (immunity)");
        assertEquals(20, d.fingers);
        assertEquals(Outcome.OVERLOAD, VesselRules.consume(d, Mode.SURVIVAL, 1000, 50, true, UNLUCKY));
        assertEquals("sukuna", d.form, "forced NORMAL Sukuna, not Heian");
        assertEquals(1000 + VesselRules.OVERLOAD_TICKS_PER_FINGER, d.overloadUntil);
        VesselRules.consume(d, Mode.SURVIVAL, 1100, 50, true, UNLUCKY);
        assertEquals(1000 + 2L * VesselRules.OVERLOAD_TICKS_PER_FINGER, d.overloadUntil, "each extra finger adds 60 s");
        assertEquals(20, d.fingers, "capped at 20");
        assertEquals(Outcome.SURGE, VesselRules.consume(d, Mode.SURVIVAL, 1200, 50, false, UNLUCKY), "not using the Vessel");
    }

    @Test
    void rejectionExtractionAndRetryCooldown() {
        ProgressionData d = new ProgressionData();
        assertEquals(Outcome.REJECTED, VesselRules.consume(d, Mode.HARDCORE, 100, 50, false, UNLUCKY));
        assertEquals(100 + 60, d.rejectionUntil);
        assertEquals(Outcome.BUSY, VesselRules.consume(d, Mode.HARDCORE, 110, 50, false, LUCKY));
        assertEquals(Rejection.PENDING, VesselRules.tick(d, 150));
        assertEquals(Rejection.EXTRACTED, VesselRules.extract(d, 150));
        assertEquals(0, d.rejectionUntil);
        assertEquals(Outcome.RETRY_COOLDOWN, VesselRules.consume(d, Mode.HARDCORE, 200, 50, false, LUCKY));
        assertEquals(Outcome.ACCEPTED, VesselRules.consume(d, Mode.HARDCORE, 150 + VesselRules.RETRY_COOLDOWN_TICKS, 50, false, LUCKY));
    }

    @Test
    void missingTheCountdownFails() {
        ProgressionData d = new ProgressionData();
        VesselRules.consume(d, Mode.SURVIVAL, 0, 50, false, UNLUCKY);
        assertEquals(Rejection.PENDING, VesselRules.tick(d, 100));
        assertEquals(Rejection.FAILED, VesselRules.tick(d, 101));
        assertEquals(0, d.rejectionUntil, "resolved once");
        assertEquals(Rejection.NONE, VesselRules.tick(d, 102));
        assertEquals(Rejection.NONE, VesselRules.extract(d, 102), "nothing to extract after it resolved");
    }

    @Test
    void creativeNeverCountsAsProgression() {
        ProgressionData d = new ProgressionData();
        assertEquals(Outcome.ACCEPTED, VesselRules.consume(d, Mode.CREATIVE, 0, 100, false, UNLUCKY));
        assertTrue(d.owned.isEmpty());
        assertTrue(d.creativeOwned.contains(VesselRules.VESSEL));
        assertEquals(0, d.fingers);
        assertEquals(0, d.earnedCapacity);
        // Regression (user report): the second Creative finger used to overload at once. It counts up to 20 first.
        for (int n = 2; n <= 20; n++) {
            assertEquals(Outcome.FINGER_ADDED, VesselRules.consume(d, Mode.CREATIVE, 10, 100, true, UNLUCKY), "finger " + n);
            assertEquals(n, VesselRules.fingersEaten(d, true));
        }
        assertEquals(0, d.overloadUntil, "no overload before the 21st finger");
        assertEquals(0, d.fingers, "Creative fingers are never legitimate progress");
        assertEquals(Outcome.OVERLOAD, VesselRules.consume(d, Mode.CREATIVE, 10, 100, true, UNLUCKY), "the 21st overloads, in Creative too");
    }

    @Test
    void creativeCountStartsFromLegitimateFingers() {
        ProgressionData d = new ProgressionData();
        d.owned.add(VesselRules.VESSEL);
        d.fingers = 19;
        assertEquals(Outcome.FINGER_ADDED, VesselRules.consume(d, Mode.CREATIVE, 0, 100, true, UNLUCKY));
        assertEquals(20, VesselRules.fingersEaten(d, true));
        assertEquals(19, d.fingers, "legitimate count untouched");
        assertEquals(Outcome.OVERLOAD, VesselRules.consume(d, Mode.CREATIVE, 0, 100, true, UNLUCKY));
    }

    @Test
    void timersSurviveSaveAndLoad() {
        ProgressionData d = new ProgressionData();
        VesselRules.consume(d, Mode.SURVIVAL, 0, 50, false, UNLUCKY);
        d.overloadUntil = 999;
        ProgressionData back = ProgressionJson.fromJson(ProgressionJson.toJson(d));
        assertEquals(d.rejectionUntil, back.rejectionUntil, "relogging can't escape the countdown");
        assertEquals(999, back.overloadUntil);
        assertEquals(com.jjkmod.core.spin.ProgressionData.SCHEMA_VERSION, ProgressionJson.fromJson("{\"schemaVersion\":4}").schemaVersion);
    }

    @Test
    void overloadBlocksManualTransformAndRevert() {
        AbilityService svc = new AbilityService(AbilityRoster.defaults(), Forms.defaults(), InnateRoster.defaults());
        ProgressionData d = new ProgressionData();
        d.owned.add(VesselRules.VESSEL);
        d.equipped = VesselRules.VESSEL;
        d.fingers = 20;
        d.energy = 10000;
        d.form = "sukuna";
        d.overloadUntil = 5000;
        assertEquals(AbilityService.Check.OVERLOADED, svc.check(d, "jjkmod:sukunas_vessel/revert", Mode.SURVIVAL, false, 100, false));
        assertEquals(AbilityService.Check.OVERLOADED, svc.check(d, "jjkmod:sukunas_vessel/heian", Mode.SURVIVAL, false, 100, false));
        assertEquals(AbilityService.Check.OK, svc.check(d, "jjkmod:sukunas_vessel/dismantle", Mode.SURVIVAL, false, 100, false),
                "earned powers still work");
        assertEquals(AbilityService.Check.OK, svc.check(d, "jjkmod:sukunas_vessel/revert", Mode.SURVIVAL, false, 6000, false));
    }

    @Test
    void curseRewardsDiminishWhenFarmed() {
        CurseRewards r = new CurseRewards();
        assertEquals(25, r.onKill(4, 0));
        for (int i = 1; i < 5; i++) assertEquals(25, r.onKill(4, i));
        assertEquals(12.5, r.onKill(4, 10), "6th weak kill in the window is halved");
        assertEquals(200, r.onKill(1, 11), "other grades unaffected");
        assertEquals(25, r.onKill(4, 11 + CurseRewards.WINDOW_TICKS + 20), "window expires");
        CurseRewards floor = new CurseRewards();
        double last = 0;
        for (int i = 0; i < 200; i++) last = floor.onKill(4, i);
        assertEquals(25.0 / 16, last, 1e-9, "never below 1/16");
        assertEquals(500, new CurseRewards().onKill(0, 0), "Special grade curse");
    }
}
