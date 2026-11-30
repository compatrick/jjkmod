package com.jjkmod.core.energy;

import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.SpinConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CursedEnergyTest {
    final ProgressionService svc = new ProgressionService(InnateRoster.defaults(), SpinConfig.defaults());

    @Test
    void baseCapacityByGradeMatchesSpec() {
        assertEquals(1000, CursedEnergy.maxCapacity(Grade.GRADE_4, 0));
        assertEquals(1500, CursedEnergy.maxCapacity(Grade.GRADE_3, 0));
        assertEquals(2500, CursedEnergy.maxCapacity(Grade.GRADE_2, 0));
        assertEquals(4000, CursedEnergy.maxCapacity(Grade.GRADE_1, 0));
        assertEquals(6000, CursedEnergy.maxCapacity(Grade.SPECIAL, 0));
        assertEquals(10000, CursedEnergy.maxCapacity(Grade.CALAMITY, 0));
        assertEquals(20000, CursedEnergy.maxCapacity(Grade.DIVINE, 0));
        assertEquals(1350, CursedEnergy.maxCapacity(Grade.GRADE_4, 350));
        assertEquals(0, CursedEnergy.maxCapacity(null, 0), "no innate yet: no reserve");
    }

    @Test
    void beginnerCanCastAtLeastFourStandardAttacks() {
        ProgressionData d = new ProgressionData();
        double max = CursedEnergy.maxCapacity(Grade.GRADE_4, 0);
        d.energy = max;
        int casts = 0;
        while (CursedEnergy.trySpend(d, CursedEnergy.COST_STANDARD, max, Mode.SURVIVAL)) casts++;
        assertTrue(casts >= 4, "spec: at least four standard attacks from a full beginner reserve, got " + casts);
    }

    @Test
    void spendFailsWithoutEnoughEnergyAndCreativeNeverDrains() {
        ProgressionData d = new ProgressionData();
        d.energy = 50;
        assertFalse(CursedEnergy.trySpend(d, 100, 1000, Mode.SURVIVAL));
        assertEquals(50, d.energy);
        assertTrue(CursedEnergy.trySpend(d, 100, 1000, Mode.CREATIVE));
        assertEquals(50, d.energy, "creative has no drain");
        assertThrows(IllegalArgumentException.class, () -> CursedEnergy.trySpend(d, -1, 1000, Mode.SURVIVAL));
    }

    @Test
    void regenRatesPerMode() {
        double max = 1000;
        assertEquals(1000 * 0.02 / 20, CursedEnergy.regenPerTick(max, Mode.SURVIVAL, false, false), 1e-12);
        assertEquals(1000 * 0.05 / 20, CursedEnergy.regenPerTick(max, Mode.SURVIVAL, true, false), 1e-12);
        assertEquals(1000 * 0.01 / 20, CursedEnergy.regenPerTick(max, Mode.HARDCORE, false, false), 1e-12);
        assertEquals(1000 * 0.03 / 20, CursedEnergy.regenPerTick(max, Mode.HARDCORE, true, false), 1e-12);
        assertEquals(0, CursedEnergy.regenPerTick(max, Mode.CREATIVE, true, false));
        assertTrue(CursedEnergy.regenPerTick(max, Mode.SURVIVAL, false, true)
                < CursedEnergy.regenPerTick(max, Mode.SURVIVAL, false, false), "combat reduces regen");
    }

    @Test
    void survivalRefillsFromEmptyInFiftySecondsPassively() {
        ProgressionData d = new ProgressionData();
        for (int t = 0; t < 50 * 20; t++) CursedEnergy.tick(d, 1000, Mode.SURVIVAL, false, false);
        assertEquals(1000, d.energy, 1e-6);
        CursedEnergy.tick(d, 1000, Mode.SURVIVAL, true, false);
        assertEquals(1000, d.energy, 1e-9, "never exceeds max");
    }

    @Test
    void switchingInnateNeverRefills() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");      // Grade 4, 1000
        d.owned.add("jjkmod:limitless");    // Special, 6000
        svc.equip(d, "jjkmod:cloning", false);
        d.energy = 200;
        svc.equip(d, "jjkmod:limitless", false);
        assertEquals(200, d.energy, "switching to a higher grade must not refill");
        d.energy = 5000;
        svc.equip(d, "jjkmod:cloning", false);
        assertEquals(1000, d.energy, "clamped to the lower max");
        svc.equip(d, "jjkmod:limitless", false);
        assertEquals(1000, d.energy, "and not restored by switching back");
    }

    @Test
    void earnedCapacityIsPermanentAcrossSwitchingAndCapped() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");
        d.owned.add("jjkmod:limitless");
        svc.equip(d, "jjkmod:cloning", false);
        assertEquals(250, CursedEnergy.addEarnedCapacity(d, 250));
        assertEquals(1250, svc.maxEnergy(d, false));
        svc.equip(d, "jjkmod:limitless", false);
        assertEquals(6250, svc.maxEnergy(d, false));
        assertEquals(0, d.energy, "earning capacity does not refill");
        CursedEnergy.addEarnedCapacity(d, 1e9);
        assertEquals(CursedEnergy.MAX_EARNED_CAPACITY, d.earnedCapacity);
        assertEquals(0, CursedEnergy.addEarnedCapacity(d, -5));
    }

    @Test
    void trainedLowGradeCanExceedFreshHigherGrade() {
        ProgressionData trained = new ProgressionData();
        CursedEnergy.addEarnedCapacity(trained, 5500);
        assertTrue(CursedEnergy.maxCapacity(Grade.GRADE_3, trained.earnedCapacity)
                > CursedEnergy.maxCapacity(Grade.SPECIAL, 0));
    }

    @Test
    void creativeEquipDoesNotChangeSurvivalCapacity() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");
        svc.equip(d, "jjkmod:cloning", false);
        svc.equip(d, "jjkmod:the_honored_one", true);
        assertEquals(10000, svc.maxEnergy(d, true));
        assertEquals(1000, svc.maxEnergy(d, false));
        d.energy = 900;
        svc.onLeaveCreative(d);
        assertEquals(900, d.energy);
    }
}
