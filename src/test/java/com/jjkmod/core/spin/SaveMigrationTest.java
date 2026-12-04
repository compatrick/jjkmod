package com.jjkmod.core.spin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 10: every progression save ever written (schema v0 to the current one) still loads with nothing lost.
 * The fixtures in src/test/resources/saves are FROZEN: each is a profile as that schema wrote it. Never regenerate or
 * edit them; when the schema changes, add a fixture for the outgoing version instead.
 */
class SaveMigrationTest {
    static final int OLDEST = 0, NEWEST_FIXTURE = 11;

    static String fixture(int v) throws Exception {
        try (InputStream in = SaveMigrationTest.class.getResourceAsStream("/saves/progression_v" + v + ".json")) {
            assertNotNull(in, "missing fixture for schema v" + v);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @ParameterizedTest(name = "schema v{0} loads into the current schema")
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11})
    void everyOldSchemaLoadsWithoutLoss(int v) throws Exception {
        ProgressionData d = ProgressionJson.fromJson(fixture(v));
        assertEquals(ProgressionData.SCHEMA_VERSION, d.schemaVersion, "not upgraded");
        // Collection, pity and spinner history: present in every version.
        assertTrue(d.owned.contains("jjkmod:limitless") && d.owned.contains("jjkmod:shrine"), "owned innates lost");
        assertEquals("jjkmod:shrine", d.equipped);
        assertEquals(37, d.pity);
        assertEquals("jjkmod:limitless", d.pityTarget);
        assertEquals(120, d.spins);
        assertEquals(2, d.duplicates.get("jjkmod:shrine"));
        assertEquals(250.0, d.earnedCapacity, 1e-9);
        // Creative test progress stays separate from earned progress.
        assertTrue(d.creativeOwned.contains("jjkmod:copy") && !d.owned.contains("jjkmod:copy"), "creative contaminated earned");
        assertEquals(3, d.creativePity);
        if (v >= 2) {
            assertTrue(d.learned.contains("jjkmod:reverse_cursed_technique"), "learned technique lost");
            assertTrue(d.trainingRewarded.contains("jjkmod:reverse_cursed_technique"), "training reward record lost (would allow a repeat reward)");
        } else {
            assertNotNull(d.learned, "v2 fields must be created for older saves");
            assertTrue(d.learned.isEmpty());
        }
        if (v >= 3) assertTrue(d.restrictionUnlocked, "a restricted v3 player must keep Heavenly Restriction access");
        if (v >= 5) assertEquals(4, d.fingers, "consumed fingers lost");
        if (v >= 6) assertEquals(3, d.missionsCompleted, "mission count lost");
        assertNotNull(d.missionReadyAt);
        assertNull(d.godChannelOff);
        assertTrue(d.vowsKnown.isEmpty() && d.vows.isEmpty() && d.creativeVows.isEmpty(), "no vows before v12");
    }

    @ParameterizedTest(name = "schema v{0} is stable after one save")
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11})
    void migratedSavesRoundTripUnchanged(int v) throws Exception {
        String once = ProgressionJson.toJson(ProgressionJson.fromJson(fixture(v)));
        String twice = ProgressionJson.toJson(ProgressionJson.fromJson(once));
        assertEquals(once, twice, "loading a migrated save again must not change it");
    }

    @Test
    void thereIsAFixtureForEveryPastSchema() throws Exception {
        // When SCHEMA_VERSION goes up, a frozen fixture for the previous version must be added (and listed above).
        assertEquals(ProgressionData.SCHEMA_VERSION - 1, NEWEST_FIXTURE,
                "add src/test/resources/saves/progression_v" + (ProgressionData.SCHEMA_VERSION - 1) + ".json and list it in the tests");
        for (int v = OLDEST; v <= NEWEST_FIXTURE; v++) fixture(v);
    }

    @Test
    void aSaveFromANewerModIsRefusedNotOverwritten() throws Exception {
        String future = fixture(NEWEST_FIXTURE).replace("\"schemaVersion\":11", "\"schemaVersion\":" + (ProgressionData.SCHEMA_VERSION + 1));
        assertThrows(RuntimeException.class, () -> ProgressionJson.fromJson(future));
    }
}
