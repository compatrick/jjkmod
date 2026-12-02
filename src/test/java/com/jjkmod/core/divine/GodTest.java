package com.jjkmod.core.divine;

import com.jjkmod.core.domain.DomainRoster;
import com.jjkmod.core.domain.DomainRules;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.SpinConfig;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GodTest {
    static final InnateRoster I = InnateRoster.defaults();
    static final TechniqueRoster T = TechniqueRoster.defaults();

    /** Everything except one requirement. */
    static ProgressionData almost(String skip) {
        ProgressionData d = new ProgressionData();
        for (Innate i : I.all()) if (!i.id().equals(GodRules.GOD) && !i.id().equals(skip)) d.owned.add(i.id());
        for (Technique t : T.available()) if (!t.id().equals(skip)) d.learned.add(t.id());
        d.fingers = "fingers".equals(skip) ? 19 : 20;
        return d;
    }

    @Test
    void requirementsAre36InnatesEveryTechniqueAnd20Fingers() {
        GodRules.Progress p = GodRules.progress(new ProgressionData(), I, T);
        assertEquals(36, p.innatesTotal(), "all 36 other innates, Fox and the 3 Calamity included");
        assertEquals(T.available().size(), p.techniquesTotal());
        assertFalse(p.complete());
        assertTrue(GodRules.progress(almost("none"), I, T).complete());
    }

    @Test
    void godAwakensOnlyWhenTheLastRequirementIsMet() {
        for (String missing : new String[]{"jjkmod:fox_spirit", "jjkmod:the_honored_one", "jjkmod:reverse_cursed_technique", "fingers"}) {
            ProgressionData d = almost(missing);
            assertFalse(GodRules.checkUnlock(d, I, T), "unlocked while missing " + missing);
            assertFalse(d.owned.contains(GodRules.GOD));
        }
        ProgressionData d = almost("none");
        assertTrue(GodRules.checkUnlock(d, I, T));
        assertTrue(d.owned.contains(GodRules.GOD));
        assertFalse(GodRules.checkUnlock(d, I, T), "only once");
    }

    @Test
    void creativeTestUnlocksNeverCount() {
        ProgressionData d = almost("jjkmod:fox_spirit");
        d.creativeOwned.add("jjkmod:fox_spirit");
        d.creativeLearned.addAll(d.learned);
        assertFalse(GodRules.checkUnlock(d, I, T), "Creative provenance must not complete legitimate progress");
    }

    @Test
    void twentyFirstFingerAscension() {
        ProgressionData s = new ProgressionData();
        assertEquals(GodRules.Ascension.NONE, GodRules.onFinger(s, Mode.SURVIVAL, false, false, 20), "not God: normal finger rules");
        assertEquals(GodRules.Ascension.NONE, GodRules.onFinger(s, Mode.SURVIVAL, true, true, 19), "under 20 fingers");
        assertEquals(GodRules.Ascension.DIVINE, GodRules.onFinger(s, Mode.SURVIVAL, true, true, 20));
        assertEquals("divine", s.ascension);
        assertEquals(GodRules.Ascension.ALREADY, GodRules.onFinger(s, Mode.SURVIVAL, true, true, 20), "never stacks");
        ProgressionData h = new ProgressionData();
        assertEquals(GodRules.Ascension.MORTAL, GodRules.onFinger(h, Mode.HARDCORE, true, true, 20));
        assertTrue(GodRules.mortal(h));
        ProgressionData c = new ProgressionData();
        assertEquals(GodRules.Ascension.DIVINE_TEST, GodRules.onFinger(c, Mode.CREATIVE, true, false, 20));
        assertNull(c.ascension, "Creative: no legitimate credit");
        ProgressionData fake = new ProgressionData();
        assertEquals(GodRules.Ascension.NONE, GodRules.onFinger(fake, Mode.SURVIVAL, true, false, 20), "not legitimately God");
    }

    @Test
    void godStatsAndMortalAscensionBuffs() {
        GodRules.Stats s = GodRules.stats(Mode.SURVIVAL, false);
        assertEquals(40, s.hearts());
        assertEquals(1.25, s.attackMultiplier(), 1e-9);
        assertEquals(0, s.resistance(), 1e-9, "no invincibility");
        GodRules.Stats h = GodRules.stats(Mode.HARDCORE, false), m = GodRules.stats(Mode.HARDCORE, true);
        assertEquals(15, h.hearts());
        assertEquals(20, m.hearts());
        assertEquals(0.15, m.resistance(), 1e-9);
        assertEquals(300, h.fullFormSeconds());
        assertEquals(600, m.fullFormSeconds());
        assertTrue(m.attackMultiplier() > h.attackMultiplier());
    }

    @Test
    void mortalAscensionRaisesEnergyAndShortensDomainCooldowns() {
        ProgressionService svc = new ProgressionService(I, SpinConfig.defaults());
        ProgressionData d = new ProgressionData();
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        double before = svc.maxEnergy(d, false);
        assertEquals(20000, before, 1e-9, "finite 20,000 starting capacity");
        d.ascension = GodRules.MORTAL;
        assertEquals(before * 1.5, svc.maxEnergy(d, false), 1e-9);
        var dom = DomainRoster.defaults().get("jjkmod:unlimited_void").orElseThrow();
        DomainRules.onEnded(d, dom, Mode.HARDCORE, 0);
        assertEquals(GodRules.MORTAL_DOMAIN_COOLDOWN_TICKS, d.cooldowns.get(DomainRules.cooldownKey(dom)));
        ProgressionData plain = new ProgressionData();
        DomainRules.onEnded(plain, dom, Mode.HARDCORE, 0);
        assertEquals(5 * 60 * 20L, plain.cooldowns.get(DomainRules.cooldownKey(dom)));
    }

    @Test
    void ascensionSurvivesSaveAndBadValuesAreDropped() {
        ProgressionData d = new ProgressionData();
        d.ascension = GodRules.MORTAL;
        assertEquals(GodRules.MORTAL, ProgressionJson.fromJson(ProgressionJson.toJson(d)).ascension);
        assertNull(ProgressionJson.fromJson("{\"schemaVersion\":9,\"ascension\":\"cheat\"}").ascension);
    }
}
