package com.jjkmod.core.challenge;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChallengeTest {

    // ------------------------------------------------------------------ Toji

    @Test
    void tojiNumbersMatchSpec() {
        assertEquals(300, TojiChallenge.bossHealth(Mode.CREATIVE));
        assertEquals(500, TojiChallenge.bossHealth(Mode.SURVIVAL));
        assertEquals(750, TojiChallenge.bossHealth(Mode.HARDCORE));
        assertEquals(60, TojiChallenge.infinityInterruptTicks(Mode.CREATIVE));
        assertEquals(100, TojiChallenge.infinityInterruptTicks(Mode.SURVIVAL));
        assertEquals(160, TojiChallenge.infinityInterruptTicks(Mode.HARDCORE));
        assertEquals(300, TojiChallenge.rctCountdownTicks(Mode.SURVIVAL));
        assertEquals(160, TojiChallenge.rctCountdownTicks(Mode.HARDCORE));
        assertEquals(-1, TojiChallenge.rctCountdownTicks(Mode.CREATIVE), "Creative is unlimited");
        assertEquals(TojiChallenge.Phase.PHYSICAL, TojiChallenge.phase(0.8));
        assertEquals(TojiChallenge.Phase.BREAKING_INFINITY, TojiChallenge.phase(0.6));
    }

    @Test
    void entryNeedsLimitlessAndIsSkillNotLuck() {
        ProgressionData d = new ProgressionData();
        assertEquals(TojiChallenge.Entry.NEED_LIMITLESS, TojiChallenge.canEnter(d, false, "jjkmod:ten_shadows", false, false));
        assertEquals(TojiChallenge.Entry.OK, TojiChallenge.canEnter(d, false, TojiChallenge.LIMITLESS, false, false));
        assertEquals(TojiChallenge.Entry.BUSY, TojiChallenge.canEnter(d, false, TojiChallenge.LIMITLESS, true, false));
        assertEquals(TojiChallenge.Entry.BOSS_NEARBY, TojiChallenge.canEnter(d, false, TojiChallenge.LIMITLESS, false, true));
        d.owned.add(TojiChallenge.HONORED_ONE);
        assertEquals(TojiChallenge.Entry.ALREADY_HONORED, TojiChallenge.canEnter(d, false, TojiChallenge.LIMITLESS, false, false));
        assertEquals(TojiChallenge.Entry.OK, TojiChallenge.canEnter(d, true, TojiChallenge.LIMITLESS, false, false), "Creative may re-test");
    }

    @Test
    void fullChallengeFlowSurvival() {
        TojiChallenge c = new TojiChallenge(Mode.SURVIVAL, 0);
        assertEquals(TojiChallenge.Stage.TUTORIAL, c.stage());
        assertTrue(c.playerProtected(), "tutorial: no timer, no damage");
        assertFalse(c.bossActive());
        assertEquals(TojiChallenge.Stage.TUTORIAL, c.tick(100_000), "the tutorial has no timer");
        assertTrue(c.onRct(10));
        assertEquals(TojiChallenge.Stage.FIGHT, c.stage());
        assertTrue(c.bossActive());
        assertFalse(c.onBossHealth(0.6, 20));
        assertTrue(c.onBossHealth(0.5, 30));
        assertEquals(TojiChallenge.Stage.NEAR_DEATH, c.stage());
        assertFalse(c.bossActive(), "Toji pauses during the countdown");
        assertEquals(300, c.countdownLeft(30));
        assertTrue(c.onRct(200));
        assertEquals(TojiChallenge.Stage.AWAKENING, c.stage());
        assertEquals(TojiChallenge.Stage.AWAKENING, c.tick(200 + TojiChallenge.AWAKENING_TICKS - 1));
        assertEquals(TojiChallenge.Stage.FINISHER, c.tick(200 + TojiChallenge.AWAKENING_TICKS));
        assertFalse(c.onFinisher(false, 400), "a miss allows a retry");
        assertEquals(TojiChallenge.Stage.FINISHER, c.stage());
        assertEquals(1, c.misses());
        assertTrue(c.onFinisher(true, 500));
        assertEquals(TojiChallenge.Stage.DONE, c.stage());
    }

    @Test
    void missedRctCountdownFailsButCreativeIsUnlimited() {
        TojiChallenge s = new TojiChallenge(Mode.HARDCORE, 0);
        s.onRct(0);
        s.onBossHealth(0.4, 10);
        assertEquals(TojiChallenge.Stage.NEAR_DEATH, s.tick(10 + 160));
        assertEquals(TojiChallenge.Stage.FAILED, s.tick(10 + 161));
        TojiChallenge c = new TojiChallenge(Mode.CREATIVE, 0);
        c.onRct(0);
        c.onBossHealth(0.4, 10);
        assertEquals(TojiChallenge.Stage.NEAR_DEATH, c.tick(10_000_000), "Creative countdown never runs out");
        assertEquals(-1, c.countdownLeft(50));
    }

    @Test
    void awakeningKeepsCreativeSeparate() {
        ProgressionData d = new ProgressionData();
        TojiChallenge.awaken(d, true);
        assertFalse(d.owned.contains(TojiChallenge.HONORED_ONE), "Creative never grants legitimate progress");
        assertTrue(d.creativeOwned.contains(TojiChallenge.HONORED_ONE));
        ProgressionData s = new ProgressionData();
        s.owned.add(TojiChallenge.LIMITLESS);
        s.equipped = TojiChallenge.LIMITLESS;
        TojiChallenge.awaken(s, false);
        assertTrue(s.owned.contains(TojiChallenge.HONORED_ONE));
        assertTrue(s.owned.contains(TojiChallenge.LIMITLESS), "Limitless is kept");
        assertEquals(TojiChallenge.HONORED_ONE, s.equipped);
    }

    // ------------------------------------------------------------------ 200% Purple

    @Test
    void purpleTableMatchesSpec() {
        assertEquals(600, Purple200.chargeTicks(Mode.CREATIVE));
        assertEquals(900, Purple200.chargeTicks(Mode.SURVIVAL));
        assertEquals(1200, Purple200.chargeTicks(Mode.HARDCORE));
        assertEquals(50, Purple200.radius(Mode.SURVIVAL, 200));
        assertEquals(50, Purple200.radius(Mode.HARDCORE, 200), "same radius: harder costs, not a smaller attack");
        assertEquals(200, Purple200.radius(Mode.CREATIVE, 500), "Creative is capped at 200");
        assertEquals(120, Purple200.radius(Mode.CREATIVE, 120));
        assertEquals(6000, Purple200.cooldownTicks(Mode.SURVIVAL));
        assertEquals(12000, Purple200.cooldownTicks(Mode.HARDCORE));
        assertEquals(0, Purple200.cooldownTicks(Mode.CREATIVE));
    }

    @Test
    void purpleCostIsTakenOnReleaseWithCooldown() {
        ProgressionData d = new ProgressionData();
        d.energy = 1000;
        assertEquals(Purple200.Check.NOT_HONORED, Purple200.check(d, Mode.SURVIVAL, 0, 1000, false));
        assertEquals(Purple200.Check.OK, Purple200.check(d, Mode.SURVIVAL, 0, 1000, true));
        assertTrue(Purple200.commit(d, Mode.SURVIVAL, 0, 1000));
        assertEquals(250, d.energy, 1e-9, "75% of max");
        assertEquals(Purple200.Check.COOLDOWN, Purple200.check(d, Mode.SURVIVAL, 10, 1000, true));
        d.cooldowns.clear();
        assertEquals(Purple200.Check.NO_ENERGY, Purple200.check(d, Mode.SURVIVAL, 10, 1000, true));
        assertFalse(Purple200.commit(d, Mode.SURVIVAL, 10, 1000), "nothing is paid without the energy");
        assertEquals(250, d.energy, 1e-9);
        ProgressionData h = new ProgressionData();
        h.energy = 1000;
        assertTrue(Purple200.commit(h, Mode.HARDCORE, 0, 1000));
        assertEquals(100, h.energy, 1e-9, "90% of max");
        ProgressionData c = new ProgressionData();
        assertEquals(Purple200.Check.OK, Purple200.check(c, Mode.CREATIVE, 0, 1000, true), "Creative: no cost");
        assertTrue(Purple200.commit(c, Mode.CREATIVE, 0, 1000));
        assertTrue(c.cooldowns.isEmpty(), "Creative: no cooldown");
    }

    @Test
    void purpleDamageFallsOffToTheEdge() {
        assertEquals(400, Purple200.damageAt(0, 50), 1e-9);
        assertTrue(Purple200.damageAt(25, 50) < 400 && Purple200.damageAt(25, 50) > 20);
        assertEquals(20, Purple200.damageAt(50, 50), 1e-9);
        assertEquals(0, Purple200.damageAt(51, 50));
    }

    // ------------------------------------------------------------------ Mahoraga

    @Test
    void ritualOddsTable() {
        ProgressionData d = new ProgressionData();
        assertEquals(50, MahoragaRitual.chance(d, Mode.SURVIVAL, false, null, 100));
        assertEquals(75, MahoragaRitual.chance(d, Mode.SURVIVAL, true, null, 100));
        assertEquals(35, MahoragaRitual.chance(d, Mode.HARDCORE, false, null, 100));
        assertEquals(50, MahoragaRitual.chance(d, Mode.HARDCORE, true, null, 100));
        assertEquals(100, MahoragaRitual.chance(d, Mode.CREATIVE, false, null, 100));
        assertEquals(0, MahoragaRitual.chance(d, Mode.CREATIVE, false, null, 0));
        assertEquals(20, MahoragaRitual.chance(d, Mode.SURVIVAL, true, 20, 100), "server override");
        d.mahoragaBonus = 15;
        assertEquals(65, MahoragaRitual.chance(d, Mode.SURVIVAL, false, null, 100));
        assertEquals(10, MahoragaRitual.threshold(Mode.SURVIVAL));
        assertEquals(5, MahoragaRitual.threshold(Mode.HARDCORE));
        assertEquals(1200, MahoragaRitual.retryTicks(Mode.SURVIVAL));
        assertEquals(2400, MahoragaRitual.retryTicks(Mode.HARDCORE));
    }

    @Test
    void rejectionsBuildToHostilityWithRetryCooldown() {
        ProgressionData d = new ProgressionData();
        long now = 1;
        for (int i = 1; i <= 4; i++) {
            assertEquals(MahoragaRitual.Outcome.REJECTED, MahoragaRitual.decide(d, Mode.HARDCORE, now, false, null, 100, () -> 0.99));
            assertEquals(MahoragaRitual.Outcome.COOLDOWN, MahoragaRitual.decide(d, Mode.HARDCORE, now + 10, false, null, 100, () -> 0.0));
            now += MahoragaRitual.retryTicks(Mode.HARDCORE);
        }
        assertEquals(MahoragaRitual.Outcome.ENRAGED, MahoragaRitual.decide(d, Mode.HARDCORE, now, false, null, 100, () -> 0.99));
        assertFalse(d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION));
        MahoragaRitual.onDefeated(d);
        assertEquals(0, d.mahoragaRejections);
        assertEquals(15, d.mahoragaBonus);
        assertFalse(d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION), "defeat never grants ownership");
        now += MahoragaRitual.retryTicks(Mode.HARDCORE);
        // 35% + 15% = 50%: a roll of 0.45 is accepted only thanks to the bonus.
        assertEquals(MahoragaRitual.Outcome.ACCEPTED, MahoragaRitual.decide(d, Mode.HARDCORE, now, false, null, 100, () -> 0.45));
        assertTrue(d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION));
        assertEquals(0, d.mahoragaBonus, "the bonus is used up");
        assertEquals(MahoragaRitual.Outcome.ALREADY_OWNED, MahoragaRitual.decide(d, Mode.HARDCORE, now + 99999, false, null, 100, () -> 0.0));
    }

    @Test
    void creativeNeverAngersMahoragaEvenAtZeroPercent() {
        ProgressionData d = new ProgressionData();
        for (int i = 0; i < 50; i++) {
            assertEquals(MahoragaRitual.Outcome.REJECTED, MahoragaRitual.decide(d, Mode.CREATIVE, i, false, null, 0, () -> 0.0));
        }
        assertEquals(0, d.mahoragaRejections, "Creative builds no patience meter");
        assertEquals(MahoragaRitual.Outcome.ACCEPTED, MahoragaRitual.decide(d, Mode.CREATIVE, 99, false, null, 100, () -> 0.99));
        assertTrue(d.creativeOwned.contains(MahoragaRitual.DIVINE_ADAPTATION));
        assertFalse(d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION), "Creative test unlock only");
    }

    @Test
    void patienceRegeneratesAndAbandonedFightsCalmDown() {
        ProgressionData d = new ProgressionData();
        MahoragaRitual.decide(d, Mode.SURVIVAL, 100, false, null, 100, () -> 0.99);
        MahoragaRitual.decide(d, Mode.SURVIVAL, 100 + 1200, false, null, 100, () -> 0.99);
        assertEquals(2, d.mahoragaRejections);
        MahoragaRitual.regen(d, 1300 + MahoragaRitual.PATIENCE_REGEN_TICKS);
        assertEquals(1, d.mahoragaRejections);
        d.mahoragaRejections = 10;
        MahoragaRitual.onFightAbandoned(d, Mode.SURVIVAL);
        assertEquals(5, d.mahoragaRejections);
    }

    @Test
    void schemaV6RoundTripsRitualAndMission() {
        ProgressionData d = new ProgressionData();
        d.mahoragaRejections = 3;
        d.mahoragaBonus = 15;
        com.jjkmod.core.mission.Missions.accept(d, "grade_2", 5, "minecraft:overworld", 10, 64, -20);
        ProgressionData r = ProgressionJson.fromJson(ProgressionJson.toJson(d));
        assertEquals(3, r.mahoragaRejections);
        assertEquals(15, r.mahoragaBonus);
        assertNotNull(r.mission);
        assertEquals("grade_2", r.mission.grade);
        assertEquals(-20, r.mission.z);
        assertEquals(2, r.mission.villagersAlive);
        ProgressionData old = ProgressionJson.fromJson("{\"schemaVersion\":5,\"fingers\":3}");
        assertEquals(ProgressionData.SCHEMA_VERSION, old.schemaVersion);
        assertNull(old.mission);
        assertNotNull(old.missionReadyAt);
        ProgressionData bad = ProgressionJson.fromJson("{\"schemaVersion\":6,\"mission\":{\"grade\":\"grade_99\",\"dimension\":\"x\"}}");
        assertNull(bad.mission, "unknown mission grades are dropped");
    }
}
