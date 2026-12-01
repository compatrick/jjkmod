package com.jjkmod.core.mission;

import com.jjkmod.core.spin.ProgressionData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MissionsTest {

    @Test
    void gradesCoverTheSpecLadder() {
        assertEquals(List.of("grade_4", "grade_3", "grade_2", "grade_1", "special", "calamity"),
                java.util.Arrays.stream(Missions.Grade.values()).map(g -> g.id).toList());
        assertEquals("rescue", Missions.Grade.GRADE_2.kind);
        assertEquals(2, Missions.Grade.GRADE_2.villagers);
        assertEquals(0, Missions.Grade.SPECIAL.curseGrade, "Special missions face a Disaster Curse");
        for (int i = 1; i < Missions.Grade.values().length; i++) {
            assertTrue(Missions.Grade.values()[i].capacity > Missions.Grade.values()[i - 1].capacity, "harder pays more");
        }
    }

    @Test
    void oneMissionAtATimeAndEncounterOnlyNearTheSite() {
        ProgressionData d = new ProgressionData();
        assertEquals(Missions.Accept.UNKNOWN, Missions.accept(d, "grade_9", 0, "minecraft:overworld", 0, 64, 0));
        assertEquals(Missions.Accept.OK, Missions.accept(d, "grade_4", 0, "minecraft:overworld", 100, 64, 0));
        assertEquals(Missions.Accept.BUSY, Missions.accept(d, "grade_3", 0, "minecraft:overworld", 0, 64, 0));
        assertFalse(Missions.shouldSpawn(d, "minecraft:overworld", 0, 0), "never spawns on a far-away player");
        assertFalse(Missions.shouldSpawn(d, "minecraft:the_nether", 100, 0), "wrong dimension");
        assertTrue(Missions.shouldSpawn(d, "minecraft:overworld", 90, 10));
        assertEquals(Missions.Progress.NONE, Missions.onEnemyDefeated(d), "nothing counts before the encounter spawns");
        d.mission.spawned = true;
        for (int i = 0; i < 4; i++) assertEquals(Missions.Progress.PROGRESS, Missions.onEnemyDefeated(d));
        assertEquals(Missions.Progress.COMPLETE, Missions.onEnemyDefeated(d));
    }

    @Test
    void completionRewardsAndCooldown() {
        ProgressionData d = new ProgressionData();
        Missions.accept(d, "special", 0, "minecraft:overworld", 0, 64, 0);
        List<String> items = Missions.complete(d, 1000, () -> 0.0);
        assertNull(d.mission);
        assertEquals(1000, d.earnedCapacity, 1e-9);
        assertEquals(1, d.missionsCompleted);
        assertTrue(items.contains("finger"), "Special missions reward a finger");
        assertEquals(Missions.Accept.COOLDOWN, Missions.accept(d, "special", 1001, "minecraft:overworld", 0, 64, 0));
        assertEquals(Missions.Accept.OK, Missions.accept(d, "grade_4", 1001, "minecraft:overworld", 0, 64, 0), "cooldowns are per grade");
        Missions.cancel(d);
        assertEquals(Missions.Accept.OK, Missions.accept(d, "special", 1000 + Missions.Grade.SPECIAL.cooldownTicks(), "minecraft:overworld", 0, 64, 0));
    }

    @Test
    void rescueFailsWhenAllVillagersAreLostAndCancelGivesNothing() {
        ProgressionData d = new ProgressionData();
        Missions.accept(d, "grade_2", 0, "minecraft:overworld", 0, 64, 0);
        d.mission.spawned = true;
        assertEquals(Missions.Progress.PROGRESS, Missions.onVillagerLost(d));
        assertEquals(Missions.Progress.FAILED, Missions.onVillagerLost(d));
        Missions.cancel(d);
        assertNull(d.mission);
        assertEquals(0, d.earnedCapacity);
        assertTrue(d.missionReadyAt.isEmpty(), "cancelling applies no cooldown");
    }

    @Test
    void leavingResetsTheEncounter() {
        ProgressionData d = new ProgressionData();
        Missions.accept(d, "grade_3", 0, "minecraft:overworld", 0, 64, 0);
        d.mission.spawned = true;
        Missions.onEnemyDefeated(d);
        Missions.resetEncounter(d);
        assertFalse(d.mission.spawned);
        assertEquals(4, d.mission.remaining);
    }

    @Test
    void calamityRewardsAreTheBiggest() {
        List<String> items = Missions.itemRewards(Missions.Grade.CALAMITY, () -> 0.0);
        assertEquals(2, items.stream().filter("finger"::equals).count());
        assertTrue(items.contains("inverted_spear"));
        assertFalse(Missions.itemRewards(Missions.Grade.CALAMITY, () -> 0.99).contains("inverted_spear"));
    }
}
