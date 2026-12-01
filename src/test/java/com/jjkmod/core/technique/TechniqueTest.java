package com.jjkmod.core.technique;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.technique.TechniqueService.CastCheck;
import com.jjkmod.core.technique.TechniqueService.LearnResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TechniqueTest {
    static final TechniqueRoster ROSTER = TechniqueRoster.defaults();
    final TechniqueService svc = new TechniqueService(ROSTER);
    static final String RCT = "jjkmod:reverse_cursed_technique";
    static final String DA = "jjkmod:domain_amplification";

    // ------------------------------------------------------------------ roster

    @Test
    void rosterHasAllSevenWithDomainAmplificationPendingRules() {
        assertEquals(7, ROSTER.all().size());
        assertEquals(6, ROSTER.available().size());
        assertFalse(ROSTER.get(DA).orElseThrow().available(), "spec 12: implement only after agreement");
        assertEquals(7, ROSTER.godChecklist().size(), "every universal technique is a God requirement");
        assertTrue(ROSTER.godChecklist().contains(DA));
    }

    @Test
    void everyAvailableTechniqueHasARegisteredGestureAndGuideEntry() {
        GestureRegistry gestures = GestureRegistry.loadDefault();
        for (Technique t : ROSTER.available()) {
            var g = gestures.get(t.gesture());
            assertTrue(g.isPresent(), t.id() + " gesture " + t.gesture() + " missing from registry");
            assertEquals("technique", g.get().category(), t.id());
            assertEquals(t, ROSTER.byGesture(t.gesture()).orElseThrow());
        }
    }

    @Test
    void specValuesForSimpleDomainAndRct() {
        Technique sd = ROSTER.get("jjkmod:simple_domain").orElseThrow();
        assertEquals(5, sd.power(), "radius 5 blocks");
        assertEquals(30 * 20, sd.durationTicks(Mode.SURVIVAL));
        assertEquals(15 * 20, sd.durationTicks(Mode.HARDCORE));
        assertEquals(20 * 20, sd.cooldownTicks(Mode.SURVIVAL));
        assertEquals(40 * 20, sd.cooldownTicks(Mode.HARDCORE));
        assertEquals(0, sd.cost(Mode.CREATIVE));
        assertEquals(0, sd.cooldownTicks(Mode.CREATIVE));
        assertEquals(300, ROSTER.get(RCT).orElseThrow().cost(Mode.SURVIVAL), "spec 13 proposed RCT cost");
        assertEquals(400, sd.cost(Mode.SURVIVAL), "spec 13 proposed Simple Domain cost");
    }

    // ------------------------------------------------------------------ casting

    private static ProgressionData withEnergy(double e) {
        ProgressionData d = new ProgressionData();
        d.energy = e;
        return d;
    }

    @Test
    void mustLearnBeforeCastingOutsideCreative() {
        ProgressionData d = withEnergy(1000);
        assertEquals(CastCheck.NOT_LEARNED, svc.check(d, RCT, Mode.SURVIVAL, false, 0, 1000));
        assertEquals(CastCheck.OK, svc.check(d, RCT, Mode.CREATIVE, false, 0, 1000), "Creative sandbox");
        d.learned.add(RCT);
        assertEquals(CastCheck.OK, svc.check(d, RCT, Mode.SURVIVAL, false, 0, 1000));
    }

    @Test
    void costAndCooldownAreEnforcedAndIndependentOfInnate() {
        ProgressionData d = withEnergy(1000);
        d.learned.add(RCT);
        svc.commit(d, RCT, Mode.SURVIVAL, false, 100, 1000);
        assertEquals(700, d.energy, 1e-9);
        assertEquals(CastCheck.COOLDOWN, svc.check(d, RCT, Mode.SURVIVAL, false, 101, 1000));
        assertEquals(59, svc.cooldownRemaining(d, RCT, 101));
        // Equipping another innate doesn't touch technique cooldowns (they live in d.cooldowns).
        d.equipped = "jjkmod:limitless";
        assertEquals(CastCheck.COOLDOWN, svc.check(d, RCT, Mode.SURVIVAL, false, 150, 1000));
        assertEquals(CastCheck.OK, svc.check(d, RCT, Mode.SURVIVAL, false, 160, 1000));
        d.energy = 100;
        assertEquals(CastCheck.NO_ENERGY, svc.check(d, RCT, Mode.SURVIVAL, false, 1000, 1000));
    }

    @Test
    void hardcoreCostsMoreForSimpleDomain() {
        ProgressionData d = withEnergy(500);
        d.learned.add("jjkmod:simple_domain");
        assertEquals(CastCheck.OK, svc.check(d, "jjkmod:simple_domain", Mode.SURVIVAL, false, 0, 6000));
        assertEquals(CastCheck.NO_ENERGY, svc.check(d, "jjkmod:simple_domain", Mode.HARDCORE, false, 0, 6000));
    }

    @Test
    void practiceIsFreeAndNeverStartsCooldowns() {
        ProgressionData d = withEnergy(0);
        assertEquals(CastCheck.OK, svc.check(d, RCT, Mode.HARDCORE, true, 0, 1000), "locked preview allowed in training");
        svc.commit(d, RCT, Mode.HARDCORE, true, 0, 1000);
        assertEquals(0, d.energy);
        assertTrue(d.cooldowns.isEmpty(), "training can't be used to manipulate cooldowns");
    }

    @Test
    void practiceDoesNotResetExistingCooldowns() {
        ProgressionData d = withEnergy(1000);
        d.learned.add(RCT);
        svc.commit(d, RCT, Mode.SURVIVAL, false, 100, 1000);
        long ready = d.cooldowns.get(RCT);
        svc.commit(d, RCT, Mode.SURVIVAL, true, 110, 1000);
        assertEquals(ready, d.cooldowns.get(RCT));
    }

    @Test
    void pendingAndUnknownTechniquesCannotBeCast() {
        ProgressionData d = withEnergy(1000);
        assertEquals(CastCheck.UNAVAILABLE, svc.check(d, DA, Mode.CREATIVE, false, 0, 1000));
        assertEquals(CastCheck.UNAVAILABLE, svc.check(d, DA, Mode.SURVIVAL, true, 0, 1000));
        assertEquals(CastCheck.UNKNOWN, svc.check(d, "jjkmod:nope", Mode.SURVIVAL, false, 0, 1000));
    }

    // ------------------------------------------------------------------ learning (Phase 3 exit tests)

    @Test
    void firstLegitimateCompletionTeachesAndRewardsOnce() {
        ProgressionData d = new ProgressionData();
        assertEquals(LearnResult.LEARNED, svc.completeTraining(d, RCT, false, false, true));
        assertTrue(d.learned.contains(RCT));
        assertEquals(TechniqueService.FIRST_TRAINING_REWARD, d.earnedCapacity);
        // No duplicate rewards: repeating the training gives nothing.
        assertEquals(LearnResult.ALREADY_KNOWN, svc.completeTraining(d, RCT, false, false, true));
        assertEquals(TechniqueService.FIRST_TRAINING_REWARD, d.earnedCapacity);
    }

    @Test
    void rewardIsNotRegrantedEvenIfLearnedStateWereLost() {
        ProgressionData d = new ProgressionData();
        svc.completeTraining(d, RCT, false, false, true);
        d.learned.clear(); // e.g. an admin edit
        assertEquals(LearnResult.LEARNED, svc.completeTraining(d, RCT, false, false, true));
        assertEquals(TechniqueService.FIRST_TRAINING_REWARD, d.earnedCapacity, "reward guard is separate");
    }

    @Test
    void lockedPreviewsGrantNothing() {
        ProgressionData d = new ProgressionData();
        String before = ProgressionJson.toJson(d);
        assertEquals(LearnResult.PREVIEW_ONLY, svc.completeTraining(d, RCT, false, true, true));
        assertEquals(before, ProgressionJson.toJson(d));
    }

    @Test
    void creativeCompletionIsTestOnly() {
        ProgressionData d = new ProgressionData();
        assertEquals(LearnResult.CREATIVE_ONLY, svc.completeTraining(d, RCT, true, false, true));
        assertTrue(d.learned.isEmpty());
        assertEquals(Set.of(RCT), d.creativeLearned);
        assertEquals(0, d.earnedCapacity);
    }

    @Test
    void scrollMustStillBeHeldAtCompletion() {
        ProgressionData d = new ProgressionData();
        assertEquals(LearnResult.MISSING_SCROLL, svc.completeTraining(d, RCT, false, false, false));
        assertTrue(d.learned.isEmpty());
    }

    @Test
    void allSixLearnableAndCastableWithoutSwitchingInnate() {
        ProgressionData d = withEnergy(100_000);
        d.equipped = "jjkmod:cloning";
        for (Technique t : ROSTER.available()) {
            assertEquals(LearnResult.LEARNED, svc.completeTraining(d, t.id(), false, false, true));
        }
        assertEquals(6, d.learned.size());
        assertFalse(svc.allLearned(d), "Domain Amplification (pending) still required for God");
        long now = 0;
        for (Technique t : ROSTER.available()) {
            assertEquals(CastCheck.OK, svc.check(d, t.id(), Mode.SURVIVAL, false, now, 100_000), t.id());
            svc.commit(d, t.id(), Mode.SURVIVAL, false, now, 100_000);
        }
        assertEquals("jjkmod:cloning", d.equipped);
    }

    @Test
    void schemaV1SaveMigratesToV2() {
        ProgressionData d = ProgressionJson.fromJson(
                "{\"schemaVersion\":1,\"owned\":[\"jjkmod:cloning\"],\"equipped\":\"jjkmod:cloning\",\"pity\":12}");
        assertEquals(ProgressionData.SCHEMA_VERSION, d.schemaVersion);
        assertEquals(List.of("jjkmod:cloning"), List.copyOf(d.owned));
        assertEquals(12, d.pity);
        assertNotNull(d.learned);
        assertTrue(d.learned.isEmpty());
        assertNotNull(d.cooldowns);
        assertNotNull(d.trainingRewarded);
    }
}
