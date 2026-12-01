package com.jjkmod.core.spin;

import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.InnateRoster;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProgressionTest {
    final ProgressionService svc = new ProgressionService(InnateRoster.defaults(), SpinConfig.defaults());

    @Test
    void firstUnlockIsSavedAndEquipped() {
        ProgressionData d = new ProgressionData();
        var out = svc.spin(d, false, Rng.seeded(1));
        assertTrue(out.isNew());
        assertEquals(Set.of(out.innate().id()), d.owned);
        assertEquals(out.innate().id(), d.equipped);
        assertEquals(1, d.spins);
    }

    @Test
    void spinningNeverDeletesUnlocksAndCountsDuplicates() {
        ProgressionData d = new ProgressionData();
        Rng rng = Rng.seeded(5);
        Set<String> seen = new LinkedHashSet<>();
        int dupes = 0;
        for (int i = 0; i < 500; i++) {
            var out = svc.spin(d, false, rng);
            if (!seen.add(out.innate().id())) {
                assertFalse(out.isNew());
                dupes++;
            }
            assertTrue(d.owned.containsAll(seen), "unlock lost at spin " + i);
        }
        assertEquals(dupes, d.duplicates.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(seen, d.owned);
    }

    @Test
    void firstEquipIsKeptOnLaterSpins() {
        ProgressionData d = new ProgressionData();
        Rng rng = Rng.seeded(3);
        String first = svc.spin(d, false, rng).innate().id();
        for (int i = 0; i < 50; i++) svc.spin(d, false, rng);
        assertEquals(first, d.equipped, "later spins don't swap the equipped innate");
    }

    // ------------------------------------------------------------------ creative separation

    @Test
    void creativeSpinsNeverTouchLegitimateProgress() {
        ProgressionData d = new ProgressionData();
        svc.spin(d, false, Rng.seeded(1));
        ProgressionData legitBefore = d.copy();
        Rng rng = Rng.seeded(2);
        for (int i = 0; i < 300; i++) svc.spin(d, true, rng);

        assertEquals(legitBefore.owned, d.owned);
        assertEquals(legitBefore.equipped, d.equipped);
        assertEquals(legitBefore.pity, d.pity);
        assertEquals(legitBefore.spins, d.spins);
        assertEquals(legitBefore.duplicates, d.duplicates);
        assertEquals(300, d.creativeSpins);
        assertFalse(d.creativeOwned.isEmpty());
        for (String id : d.creativeOwned) assertFalse(d.owned.contains(id));
    }

    @Test
    void creativeEquipIsTemporaryAndRevertsOnLeavingCreative() {
        ProgressionData d = new ProgressionData();
        svc.spin(d, false, Rng.seeded(1));
        String legit = d.equipped;
        assertEquals(ProgressionService.EquipResult.OK, svc.equip(d, "jjkmod:sukunas_vessel", true),
                "Creative may test any innate, including Calamity");
        assertEquals("jjkmod:sukunas_vessel", svc.effectiveInnate(d, true).orElseThrow().id());
        assertEquals(legit, svc.effectiveInnate(d, false).orElseThrow().id(), "survival view unaffected");
        assertEquals(legit, d.equipped);

        svc.onLeaveCreative(d);
        assertNull(d.creativeEquipped);
        assertEquals(legit, svc.effectiveInnate(d, true).orElseThrow().id());
    }

    @Test
    void godOfJujutsuNeedsCreativeAwakeningAndIsRevokedOnLeaving() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");
        d.equipped = "jjkmod:cloning";
        assertEquals(ProgressionService.EquipResult.NOT_ALLOWED_YET, svc.equip(d, "jjkmod:god_of_jujutsu", true));
        assertFalse(svc.creativeAwaken(d, "jjkmod:god_of_jujutsu", false), "awakening is Creative-only");
        assertTrue(svc.creativeAwaken(d, "jjkmod:god_of_jujutsu", true));
        assertEquals("jjkmod:god_of_jujutsu", d.creativeEquipped);
        assertFalse(d.owned.contains("jjkmod:god_of_jujutsu"), "never legitimate progress");
        assertEquals(ProgressionService.EquipResult.OK, svc.equip(d, "jjkmod:god_of_jujutsu", true));
        ProgressionService.LeaveResult r = svc.onLeaveCreative(d);
        assertTrue(r.divineRevoked(), "\"So you do not choose me.\"");
        assertNull(d.creativeEquipped);
        assertFalse(d.creativeOwned.contains("jjkmod:god_of_jujutsu"), "must awaken again next time");
        assertEquals("jjkmod:cloning", d.equipped);
        assertEquals(ProgressionService.EquipResult.NOT_ALLOWED_YET, svc.equip(d, "jjkmod:god_of_jujutsu", true));
    }

    @Test
    void foxCanBeAwakenedInCreativeAndOnlyThoseTwo() {
        ProgressionData d = new ProgressionData();
        assertTrue(svc.creativeAwaken(d, "jjkmod:fox_spirit", true));
        assertEquals("jjkmod:fox_spirit", d.creativeEquipped);
        assertFalse(svc.creativeAwaken(d, "jjkmod:limitless", true), "only God and Fox have an Awaken button");
        assertFalse(svc.onLeaveCreative(d).divineRevoked());
        assertTrue(d.owned.isEmpty());
    }

    @Test
    void heavenlyRestrictionScrollUnlocksOnce() {
        ProgressionData d = new ProgressionData();
        assertFalse(svc.canSwitchRestriction(d, false), "locked in Survival before the scroll");
        assertTrue(svc.canSwitchRestriction(d, true), "Creative can always test it");
        assertEquals(ProgressionService.RestrictionUnlock.NOT_NEEDED_IN_CREATIVE, svc.unlockRestriction(d, true));
        assertFalse(d.restrictionUnlocked, "Creative use doesn't count as progression");
        assertEquals(ProgressionService.RestrictionUnlock.UNLOCKED, svc.unlockRestriction(d, false));
        assertTrue(svc.canSwitchRestriction(d, false));
        assertEquals(ProgressionService.RestrictionUnlock.ALREADY_UNLOCKED, svc.unlockRestriction(d, false));
        // Leaving the restriction is always allowed, even if somehow not unlocked.
        ProgressionData stuck = new ProgressionData();
        stuck.restricted = true;
        assertTrue(svc.canSwitchRestriction(stuck, false));
    }

    @Test
    void v3SavesMigrateRestrictionAccess() {
        assertTrue(ProgressionJson.fromJson("{\"schemaVersion\":3,\"restricted\":true}").restrictionUnlocked,
                "players already restricted keep access");
        assertFalse(ProgressionJson.fromJson("{\"schemaVersion\":3}").restrictionUnlocked);
        assertEquals(ProgressionData.SCHEMA_VERSION, ProgressionJson.fromJson("{\"schemaVersion\":3}").schemaVersion);
    }

    @Test
    void leavingCreativeDropsTestForms() {
        ProgressionData d = new ProgressionData();
        d.owned.add("jjkmod:cloning");
        d.equipped = "jjkmod:cloning";
        svc.creativeAwaken(d, "jjkmod:fox_spirit", true);
        d.form = "fox";
        svc.onLeaveCreative(d);
        assertNull(d.form, "a Creative-test fox form doesn't survive into Survival");
    }

    @Test
    void survivalEquipRequiresOwnership() {
        ProgressionData d = new ProgressionData();
        assertEquals(ProgressionService.EquipResult.NOT_OWNED, svc.equip(d, "jjkmod:limitless", false));
        assertEquals(ProgressionService.EquipResult.UNKNOWN, svc.equip(d, "jjkmod:nope", false));
        d.owned.add("jjkmod:limitless");
        assertEquals(ProgressionService.EquipResult.OK, svc.equip(d, "jjkmod:limitless", false));
        assertEquals("jjkmod:limitless", d.equipped);
    }

    @Test
    void creativePityIsSeparate() {
        ProgressionData d = new ProgressionData();
        Rng unlucky = () -> 0.999999;
        for (int i = 0; i < 40; i++) svc.spin(d, true, unlucky);
        assertEquals(40, d.creativePity);
        assertEquals(0, d.pity);
    }

    // ------------------------------------------------------------------ persistence

    @Test
    void jsonRoundTripPreservesEverything() {
        ProgressionData d = new ProgressionData();
        Rng rng = Rng.seeded(11);
        for (int i = 0; i < 120; i++) svc.spin(d, false, rng);
        for (int i = 0; i < 10; i++) svc.spin(d, true, rng);
        svc.setTarget(d, "jjkmod:ten_shadows");
        d.earnedCapacity = 350;
        d.energy = 777.5;

        ProgressionData back = ProgressionJson.fromJson(ProgressionJson.toJson(d));
        assertEquals(ProgressionJson.toJson(d), ProgressionJson.toJson(back));
        assertEquals(d.owned, back.owned);
        assertEquals(d.pity, back.pity);
        assertEquals("jjkmod:ten_shadows", back.pityTarget);
        assertEquals(new java.util.ArrayList<>(d.owned), new java.util.ArrayList<>(back.owned), "unlock order kept");
    }

    @Test
    void migratesUnversionedDataAndSanitizes() {
        ProgressionData d = ProgressionJson.fromJson(
                "{\"owned\":[\"jjkmod:cloning\",null],\"equipped\":\"jjkmod:limitless\",\"pity\":-4,\"energy\":\"NaN\"}");
        assertEquals(ProgressionData.SCHEMA_VERSION, d.schemaVersion);
        assertEquals(Set.of("jjkmod:cloning"), d.owned);
        assertNull(d.equipped, "can't have an unowned innate equipped");
        assertEquals(0, d.pity);
        assertEquals(0, d.energy);
        assertNotNull(d.creativeOwned);
    }

    @Test
    void blankDataIsFreshProfile() {
        ProgressionData d = ProgressionJson.fromJson("");
        assertTrue(d.owned.isEmpty());
        assertEquals(0, d.pity);
    }

    @Test
    void corruptOrFutureDataIsRejectedNotOverwritten() {
        assertThrows(ProgressionJson.CorruptProgressionException.class, () -> ProgressionJson.fromJson("{not json"));
        assertThrows(ProgressionJson.CorruptProgressionException.class,
                () -> ProgressionJson.fromJson("{\"schemaVersion\":999}"));
    }

    @Test
    void deterministicPitySequenceIsReproducible() {
        ProgressionData a = new ProgressionData(), b = new ProgressionData();
        Rng ra = Rng.seeded(2024), rb = Rng.seeded(2024);
        for (int i = 0; i < 400; i++) {
            assertEquals(svc.spin(a, false, ra).innate().id(), svc.spin(b, false, rb).innate().id());
        }
        assertEquals(ProgressionJson.toJson(a), ProgressionJson.toJson(b));
    }

    @Test
    void specialsAlwaysArriveWithinHundredSpins() {
        ProgressionData d = new ProgressionData();
        Rng rng = Rng.seeded(77);
        int sinceSpecial = 0;
        for (int i = 0; i < 20_000; i++) {
            var out = svc.spin(d, false, rng);
            sinceSpecial = out.innate().grade() == Grade.SPECIAL ? 0 : sinceSpecial + 1;
            assertTrue(sinceSpecial < 100);
        }
    }
}
