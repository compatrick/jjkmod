package com.jjkmod.core.vow;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.vow.VowRules.Result;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VowRulesTest {
    static final String GLASS = "glass_cannon", SACRIFICE = "energy_sacrifice", LAST = "last_stand",
            SPECIALIST = "domain_specialist", OUTPUT = "maximum_output";

    static ProgressionData knowing(String... ids) {
        ProgressionData d = new ProgressionData();
        for (String id : ids) assertEquals(VowRules.Learn.LEARNED, VowRules.learn(d, id, false));
        return d;
    }

    @Test
    void scrollsTeachOnceAndCreativeKnowsEverything() {
        ProgressionData d = new ProgressionData();
        assertEquals(VowRules.Learn.LEARNED, VowRules.learn(d, GLASS, false));
        assertEquals(VowRules.Learn.ALREADY_KNOWN, VowRules.learn(d, GLASS, false), "a second scroll is not used up");
        assertEquals(VowRules.Learn.UNKNOWN, VowRules.learn(d, "infinite_power", false));
        assertEquals(VowRules.Learn.CREATIVE, VowRules.learn(d, SACRIFICE, true));
        assertFalse(d.vowsKnown.contains(SACRIFICE), "Creative scroll use must not teach the earned profile");
        assertTrue(VowRules.known(d, true, OUTPUT), "Creative can test any vow");
        assertFalse(VowRules.known(d, false, OUTPUT));
    }

    @Test
    void swearingNeedsTheVowAndAllowsTwoAtMost() {
        ProgressionData d = knowing(GLASS, SACRIFICE, LAST);
        assertEquals(Result.NOT_KNOWN, VowRules.swear(d, OUTPUT, Mode.SURVIVAL, 0));
        assertEquals(Result.UNKNOWN, VowRules.swear(d, "nope", Mode.SURVIVAL, 0));
        assertEquals(Result.OK, VowRules.swear(d, GLASS, Mode.SURVIVAL, 0));
        assertEquals(Result.ALREADY_SWORN, VowRules.swear(d, GLASS, Mode.SURVIVAL, 0));
        assertEquals(Result.OK, VowRules.swear(d, SACRIFICE, Mode.SURVIVAL, 0));
        assertEquals(Result.TOO_MANY, VowRules.swear(d, LAST, Mode.SURVIVAL, 0));
        assertEquals(2, d.vows.size());
    }

    @Test
    void breakingNeedsTheHoldDrainsEnergyAndLocks() {
        ProgressionData d = knowing(GLASS, LAST);
        d.energy = 500;
        assertEquals(Result.OK, VowRules.swear(d, GLASS, Mode.SURVIVAL, 1000));
        assertEquals(Result.TOO_SOON, VowRules.breakVow(d, GLASS, Mode.SURVIVAL, 1000 + VowRules.MIN_HOLD_TICKS - 1));
        assertEquals(500, d.energy, 1e-9, "a refused break costs nothing");
        long at = 1000 + VowRules.MIN_HOLD_TICKS;
        assertEquals(Result.OK, VowRules.breakVow(d, GLASS, Mode.SURVIVAL, at));
        assertEquals(0, d.energy, 1e-9, "breaking drains all cursed energy");
        assertEquals(Result.LOCKED, VowRules.swear(d, LAST, Mode.SURVIVAL, at + 1));
        assertEquals(Result.OK, VowRules.swear(d, LAST, Mode.SURVIVAL, at + VowRules.lockTicks(Mode.SURVIVAL)));
        assertEquals(Result.NOT_SWORN, VowRules.breakVow(d, GLASS, Mode.SURVIVAL, at * 10));
    }

    @Test
    void hardcoreLocksLongerAndCreativeNotAtAll() {
        assertTrue(VowRules.lockTicks(Mode.HARDCORE) > VowRules.lockTicks(Mode.SURVIVAL));
        assertEquals(0, VowRules.lockTicks(Mode.CREATIVE));
    }

    @Test
    void creativeTestsFreelyAndSeparately() {
        ProgressionData d = new ProgressionData();
        d.energy = 300;
        assertEquals(Result.OK, VowRules.swear(d, OUTPUT, Mode.CREATIVE, 0));
        assertTrue(d.creativeVows.contains(OUTPUT) && d.vows.isEmpty(), "Creative vows must not touch earned vows");
        assertEquals(Result.OK, VowRules.breakVow(d, OUTPUT, Mode.CREATIVE, 1), "no minimum hold in Creative");
        assertEquals(300, d.energy, 1e-9, "no penalty in Creative");
        assertEquals(0, d.vowLockUntil);
        VowRules.swear(d, GLASS, Mode.CREATIVE, 2);
        VowRules.onLeaveCreative(d);
        assertTrue(d.creativeVows.isEmpty(), "Creative vows end when leaving Creative");
    }

    @Test
    void effectsMatchTheProposedNumbers() {
        ProgressionData d = knowing(GLASS, LAST, SACRIFICE, SPECIALIST, OUTPUT);
        assertEquals(1, VowRules.damageMultiplier(d, false, 1), 1e-9);
        VowRules.swear(d, GLASS, Mode.SURVIVAL, 0);
        VowRules.swear(d, LAST, Mode.SURVIVAL, 0);
        assertEquals(0.5, VowRules.maxHealthFactor(d, false), 1e-9);
        assertEquals(1.3, VowRules.damageMultiplier(d, false, 0.9), 1e-9);
        assertEquals(1.3 * 1.5, VowRules.damageMultiplier(d, false, 0.3), 1e-9, "Last Stand at 30% health stacks with Glass Cannon");
        assertFalse(VowRules.rctAllowed(d, false));
        assertTrue(VowRules.rctAllowed(d, true), "earned vows don't apply to Creative tests");
        ProgressionData e = knowing(SACRIFICE, SPECIALIST);
        VowRules.swear(e, SACRIFICE, Mode.SURVIVAL, 0);
        VowRules.swear(e, SPECIALIST, Mode.SURVIVAL, 0);
        assertEquals(1.25, VowRules.capacityFactor(e, false), 1e-9);
        assertEquals(0.6, VowRules.regenFactor(e, false), 1e-9);
        assertEquals(1.3, VowRules.domainDurationFactor(e, false), 1e-9);
        assertEquals(1.5, VowRules.domainCooldownFactor(e, false), 1e-9);
        assertEquals(1, VowRules.chargeFactor(e, false), 1e-9);
    }

    @Test
    void savedVowsSurviveAndCorruptOnesAreRepaired() {
        ProgressionData d = knowing(GLASS, OUTPUT);
        VowRules.swear(d, GLASS, Mode.SURVIVAL, 42);
        ProgressionData back = ProgressionJson.fromJson(ProgressionJson.toJson(d));
        assertTrue(back.vows.contains(GLASS) && back.vowSince.get(GLASS) == 42L);
        // A tampered save: unknown vows, sworn-but-unknown, three sworn, negative lock.
        String bad = ProgressionJson.toJson(d).replace("\"vows\":[\"glass_cannon\"]",
                "\"vows\":[\"glass_cannon\",\"maximum_output\",\"energy_sacrifice\",\"god_mode\"]").replace("\"vowLockUntil\":0", "\"vowLockUntil\":-5");
        ProgressionData fixed = ProgressionJson.fromJson(bad);
        assertFalse(fixed.vows.contains("god_mode"));
        assertFalse(fixed.vows.contains("energy_sacrifice"), "a vow that was never learned can't be sworn");
        assertTrue(fixed.vows.size() <= VowRules.MAX_ACTIVE);
        assertEquals(0, fixed.vowLockUntil);
    }
}
