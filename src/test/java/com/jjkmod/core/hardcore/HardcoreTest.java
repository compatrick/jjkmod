package com.jjkmod.core.hardcore;

import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.SpinConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class HardcoreTest {

    static ProgressionData god() {
        ProgressionData d = new ProgressionData();
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        return d;
    }

    @Test
    void onlyALegitimateEquippedGodInSurvivalQualifies() {
        assertEquals(HardcoreRules.Verdict.QUALIFIED, HardcoreRules.judge(god(), true, false, false));
        assertEquals(HardcoreRules.Verdict.NOT_GOD, HardcoreRules.judge(new ProgressionData(), true, false, false));
        ProgressionData creativeGod = new ProgressionData();
        creativeGod.creativeOwned.add(GodRules.GOD);
        creativeGod.creativeEquipped = GodRules.GOD;
        assertEquals(HardcoreRules.Verdict.NOT_GOD, HardcoreRules.judge(creativeGod, true, false, false), "no Creative bypass");
        ProgressionData unequipped = god();
        unequipped.equipped = "jjkmod:limitless";
        assertEquals(HardcoreRules.Verdict.NOT_EQUIPPED, HardcoreRules.judge(unequipped, true, false, false));
        assertEquals(HardcoreRules.Verdict.NOT_SURVIVAL, HardcoreRules.judge(god(), false, false, false));
        assertEquals(HardcoreRules.Verdict.HARDCORE_WORLD, HardcoreRules.judge(god(), true, true, false));
        assertEquals(HardcoreRules.Verdict.ALREADY, HardcoreRules.judge(god(), true, false, true));
        ProgressionData assisted = god();
        assisted.adminAssisted = true;
        assertEquals(HardcoreRules.Verdict.ADMIN_ASSISTED, HardcoreRules.judge(assisted, true, false, false));
    }

    @Test
    void aGuaranteedSpinMarksTheProfileAsAdminAssistedButCreativeDoesNot() {
        ProgressionService svc = new ProgressionService(InnateRoster.defaults(), SpinConfig.defaults());
        String special = InnateRoster.defaults().ofGrade(Grade.SPECIAL).stream().filter(Innate::spinnable).findFirst().orElseThrow().id();
        ProgressionData c = new ProgressionData();
        svc.guaranteeNextSpin(c, special);
        svc.spin(c, true, () -> 0.99);
        assertFalse(c.adminAssisted, "a Creative test spin is never progress anyway");
        ProgressionData s = new ProgressionData();
        svc.guaranteeNextSpin(s, special);
        svc.spin(s, false, () -> 0.99);
        assertTrue(s.adminAssisted);
        assertTrue(ProgressionJson.fromJson(ProgressionJson.toJson(s)).adminAssisted, "persists");
    }

    @Test
    void endingsUseTheExactSpecLinesAndTheWaitingOneNeverMentionsHardcore() {
        assertEquals("Very well. We shall wait.", HardcoreRules.WAITING.get(HardcoreRules.WAITING.size() - 1));
        assertEquals("Only time will tell.", HardcoreRules.QUALIFYING.get(HardcoreRules.QUALIFYING.size() - 1));
        assertEquals("Something even a god should fear.", HardcoreRules.QUALIFYING.get(6));
        for (String line : HardcoreRules.WAITING) assertFalse(line.toLowerCase().contains("hardcore"), line);
        assertEquals("Even gods have only one life.", HardcoreRules.TAGLINE);
        assertEquals("All right. I will unlock it.", HardcoreRules.ACCEPT);
    }

    @Test
    void eligibilityPersistsOutsideWorldsAndSurvivesReload(@TempDir Path dir) {
        Path f = dir.resolve("jjkmod").resolve("hardcore_eligibility.json");
        EligibilityStore s = new EligibilityStore(f);
        assertFalse(s.isEligible("abc"));
        assertTrue(s.grant("abc", "Player", 1L));
        assertTrue(new EligibilityStore(f).isEligible("abc"), "kept after reload (and after a Hardcore death)");
        assertFalse(new EligibilityStore(f).isEligible("other"));
    }

    @Test
    void oneUnlocksItAndAllGetIt(@TempDir Path dir) {
        Path f = dir.resolve("e.json");
        EligibilityStore s = new EligibilityStore(f);
        assertFalse(s.anyUnlocked());
        assertTrue(s.grant("alice", "Alice", 100));
        assertTrue(s.anyUnlocked(), "one player unlocking counts for everyone");
        assertEquals("Alice", s.firstUnlocker());
        // A shared unlock on another installation: eligible, credited, but not itself an "earned" unlock.
        EligibilityStore bob = new EligibilityStore(dir.resolve("bob.json"));
        assertTrue(bob.grant("bob", "Bob", 200, "Alice"));
        assertTrue(bob.isEligible("bob"));
        assertEquals("Alice", bob.sharedBy("bob"));
        assertFalse(bob.anyUnlocked(), "a shared unlock doesn't make Bob's game an unlock source for others");
        assertEquals("Alice", new EligibilityStore(dir.resolve("bob.json")).sharedBy("bob"), "kept after reload");
        // Earning it later upgrades the record; a share never downgrades an earned one.
        assertTrue(bob.grant("bob", "Bob", 300));
        assertNull(bob.sharedBy("bob"));
        assertTrue(bob.grant("bob", "Bob", 400, "Carol"));
        assertNull(bob.sharedBy("bob"), "an earned unlock was downgraded to shared");
    }

    @Test
    void aCorruptEligibilityFileIsNeverOverwritten(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("hardcore_eligibility.json");
        Files.writeString(f, "{ this is not json");
        EligibilityStore s = new EligibilityStore(f);
        assertTrue(s.readOnly());
        assertFalse(s.grant("abc", "Player", 1L));
        assertEquals("{ this is not json", Files.readString(f), "the original stays untouched");
    }
}
