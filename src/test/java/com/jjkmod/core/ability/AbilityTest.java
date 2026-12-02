package com.jjkmod.core.ability;

import com.jjkmod.core.ability.AbilityService.Check;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.gesture.GestureDefinition;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AbilityTest {
    static final AbilityRoster ROSTER = AbilityRoster.defaults();
    static final InnateRoster INNATES = InnateRoster.defaults();
    final AbilityService svc = new AbilityService(ROSTER, Forms.defaults(), INNATES);

    // ------------------------------------------------------------------ sheets (exit test: each ability sheet complete)

    @Test
    void everyInnateExceptGodHasACompleteSheet() {
        for (Innate i : INNATES.all()) {
            List<Ability> list = ROSTER.forInnate(i.id());
            if (i.id().equals(AbilityService.GOD)) {
                // God channels other innates (nested wheel); its own sheet: Full God (Phase 7) and Throne of Eternity (Phase 6).
                assertEquals(List.of("jjkmod:god_of_jujutsu/full_god", "jjkmod:god_of_jujutsu/domain_throne_of_eternity"),
                        list.stream().map(Ability::id).toList());
                continue;
            }
            assertTrue(list.size() >= 3, i.id() + " needs at least 3 abilities, has " + list.size());
            for (Ability a : list) {
                assertFalse(a.name().isBlank(), a.id());
                assertFalse(a.description().isBlank(), a.id());
                assertFalse(a.effects().isEmpty(), a.id());
            }
        }
        for (String innate : ROSTER.innatesWithSheets()) assertTrue(INNATES.contains(innate), "sheet for unknown innate " + innate);
    }

    @Test
    void lowGradesCanUseTheirOwnTechniques() {
        // Spec 13: scale costs so low grades can use their own techniques; at least four casts from a full reserve.
        for (Innate i : INNATES.all()) {
            List<Ability> list = ROSTER.forInnate(i.id());
            if (list.isEmpty()) continue;
            double base = CursedEnergy.maxCapacity(i.grade(), 0);
            double cheapestPaid = list.stream().mapToDouble(Ability::cost).filter(c -> c > 0).min().orElse(0);
            assertTrue(cheapestPaid * 4 <= base, i.id() + ": cheapest ability " + cheapestPaid + " vs base " + base);
            for (Ability a : list) assertTrue(a.cost() <= base, a.id() + " costs more than a fresh " + i.grade() + " reserve");
        }
    }

    @Test
    void everyDomainHasACastAbilityOnItsInnate() {
        var domains = com.jjkmod.core.domain.DomainRoster.defaults();
        assertEquals(12, domains.all().size());
        for (var dom : domains.all()) {
            assertTrue(INNATES.contains(dom.innate()), dom.id() + ": unknown innate");
            Ability a = ROSTER.get(dom.abilityId()).orElseThrow(() -> new AssertionError("no cast ability for " + dom.id()));
            assertEquals(dom.innate(), a.innate());
            assertTrue(a.name().startsWith("Domain Expansion: "));
            assertEquals("domain", a.effects().get(0).type());
        }
        // Domains are the only Domain Expansion abilities (no stray hand-written ones in abilities.json).
        long named = ROSTER.all().stream().filter(a -> a.name().startsWith("Domain Expansion")).count();
        assertEquals(domains.all().size(), named);
    }

    // ------------------------------------------------------------------ gestures (exit test: unique gesture tests)

    @Test
    void everyAbilityHasAGuideEntryAndAllSignsAreUniqueInContext() {
        GestureRegistry full = GestureRegistry.full();
        assertEquals(List.of(), full.findConflicts(), "sign conflicts");
        for (Ability a : ROSTER.all()) {
            GestureDefinition g = full.get(a.id()).orElseThrow(() -> new AssertionError("no gesture for " + a.id()));
            assertEquals(AbilityRoster.category(a.innate()), g.category());
            assertFalse(g.instructions().isBlank());
            assertFalse(g.controllerInstructions().isBlank());
            assertFalse(g.desktopInstructions().isBlank());
        }
    }

    @Test
    void sameSignInDifferentInnatesIsAllowedButNotWithinOne() {
        GestureRegistry reg = GestureRegistry.loadDefault();
        AbilityRoster r = ROSTER;
        // Two innates both use "point": fine.
        reg.register(GestureRegistry.parse(r.gestureJson(r.get("jjkmod:straw_doll/nails").orElseThrow())));
        reg.register(GestureRegistry.parse(r.gestureJson(r.get("jjkmod:shrine/dismantle").orElseThrow())));
        assertTrue(reg.findConflicts().isEmpty());
        // A second "point" ability inside Shrine would collide.
        var json = r.gestureJson(r.get("jjkmod:shrine/dismantle").orElseThrow());
        json.addProperty("id", "jjkmod:shrine/dup");
        reg.register(GestureRegistry.parse(json));
        assertEquals(1, reg.findConflicts().size());
    }

    // ------------------------------------------------------------------ cast rules

    private static ProgressionData owner(String innate, double energy) {
        ProgressionData d = new ProgressionData();
        d.owned.add(innate);
        d.equipped = innate;
        d.energy = energy;
        return d;
    }

    @Test
    void onlyTheActiveInnatesAbilitiesWork() {
        ProgressionData d = owner("jjkmod:limitless", 6000);
        assertEquals(Check.OK, svc.check(d, "jjkmod:limitless/blue", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.NOT_ACTIVE, svc.check(d, "jjkmod:shrine/dismantle", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.UNKNOWN, svc.check(d, "jjkmod:nope/x", Mode.SURVIVAL, false, 0, false));
    }

    @Test
    void costCooldownAndHardcoreMultipliers() {
        ProgressionData d = owner("jjkmod:limitless", 6000);
        Ability blue = ROSTER.get("jjkmod:limitless/blue").orElseThrow();
        assertEquals(300, svc.cost(blue, Mode.SURVIVAL, 1), 1e-9);
        assertEquals(375, svc.cost(blue, Mode.HARDCORE, 1), 1e-9);
        assertEquals(0, svc.cost(blue, Mode.CREATIVE, 1));
        assertEquals(100, svc.cooldownTicks(blue, Mode.SURVIVAL));
        assertEquals(150, svc.cooldownTicks(blue, Mode.HARDCORE));
        svc.commit(d, blue.id(), Mode.SURVIVAL, false, 1000, 6000, 1);
        assertEquals(5700, d.energy, 1e-9);
        assertEquals(Check.COOLDOWN, svc.check(d, blue.id(), Mode.SURVIVAL, false, 1050, false));
        assertEquals(Check.OK, svc.check(d, blue.id(), Mode.SURVIVAL, false, 1100, false));
        d.energy = 10;
        assertEquals(Check.NO_ENERGY, svc.check(d, blue.id(), Mode.SURVIVAL, false, 2000, false));
        assertEquals(Check.OK, svc.check(d, blue.id(), Mode.SURVIVAL, true, 2000, false), "practice is free");
    }

    @Test
    void godChannelsAnyInnate() {
        ProgressionData d = new ProgressionData();
        d.creativeOwned.add(AbilityService.GOD);
        d.creativeEquipped = AbilityService.GOD;
        assertNull(svc.activeInnate(d, true), "no channel chosen yet");
        assertEquals(Check.NOT_ACTIVE, svc.check(d, "jjkmod:shrine/dismantle", Mode.CREATIVE, false, 0, false));
        d.godChannel = "jjkmod:shrine";
        assertEquals(Check.OK, svc.check(d, "jjkmod:shrine/dismantle", Mode.CREATIVE, false, 0, false));
        assertEquals(Check.NOT_ACTIVE, svc.check(d, "jjkmod:limitless/blue", Mode.CREATIVE, false, 0, false));
        assertTrue(svc.ownsInnate(d, "jjkmod:limitless", true), "God has all innates");
    }

    @Test
    void heavenlyRestrictionBlocksAllCursedTechniques() {
        ProgressionData d = owner("jjkmod:limitless", 6000);
        d.restricted = true;
        assertEquals(Check.RESTRICTED, svc.check(d, "jjkmod:limitless/blue", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.RESTRICTED, AbilityService.globalBlockStatic(d, false));
        d.learned.add("jjkmod:reverse_cursed_technique");
        assertEquals(com.jjkmod.core.technique.TechniqueService.CastCheck.RESTRICTED,
                new com.jjkmod.core.technique.TechniqueService(com.jjkmod.core.technique.TechniqueRoster.defaults())
                        .check(d, "jjkmod:reverse_cursed_technique", Mode.SURVIVAL, false, 0, 6000), "no RCT either");
    }

    @Test
    void foxFormBlocksOtherTechniquesUnlessGod() {
        ProgressionData d = owner(AbilityService.FOX, 6000);
        d.form = "fox";
        assertEquals(Check.OK, svc.check(d, "jjkmod:fox_spirit/fox_dash", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.FORM_BLOCKS, AbilityService.globalBlockStatic(d, false));
        d.creativeOwned.add(AbilityService.GOD);
        d.creativeEquipped = AbilityService.GOD;
        d.godChannel = "jjkmod:shrine";
        assertNull(AbilityService.globalBlockStatic(d, true), "God may combine fox form with techniques");
        assertEquals(Check.OK, svc.check(d, "jjkmod:shrine/dismantle", Mode.CREATIVE, false, 0, false));
    }

    @Test
    void formAndFingerRequirements() {
        ProgressionData d = owner("jjkmod:sukunas_vessel", 10000);
        assertEquals(Check.FORM_REQUIRED, svc.check(d, "jjkmod:sukunas_vessel/dismantle", Mode.SURVIVAL, false, 0, false));
        d.form = "sukuna";
        assertEquals(Check.FINGERS_REQUIRED, svc.check(d, "jjkmod:sukunas_vessel/dismantle", Mode.SURVIVAL, false, 0, false));
        d.fingers = 1;
        assertEquals(Check.OK, svc.check(d, "jjkmod:sukunas_vessel/dismantle", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.FINGERS_REQUIRED, svc.check(d, "jjkmod:sukunas_vessel/cleave", Mode.SURVIVAL, false, 0, false));
        assertEquals(Check.FINGERS_REQUIRED, svc.check(d, "jjkmod:sukunas_vessel/heian", Mode.SURVIVAL, false, 0, false));
        d.fingers = 20;
        assertEquals(Check.OK, svc.check(d, "jjkmod:sukunas_vessel/heian", Mode.SURVIVAL, false, 0, false));
        // Creative behaves as if all 20 fingers were consumed.
        ProgressionData c = new ProgressionData();
        c.creativeEquipped = "jjkmod:sukunas_vessel";
        assertEquals(Check.OK, svc.check(c, "jjkmod:sukunas_vessel/heian", Mode.CREATIVE, false, 0, false));
    }

    @Test
    void mimicryOnlyCopiesOwnedInnates() {
        ProgressionData d = owner("jjkmod:copy", 6000);
        assertFalse(svc.canStoreInCopy(d, "jjkmod:limitless/blue", false), "no progression bypass");
        d.owned.add("jjkmod:limitless");
        assertTrue(svc.canStoreInCopy(d, "jjkmod:limitless/blue", false));
        assertFalse(svc.canStoreInCopy(d, "jjkmod:copy/rika", false), "can't copy Copy");
        assertFalse(svc.canStoreInCopy(d, "jjkmod:sukunas_vessel/transform", false), "no transformations");
        assertEquals(Check.OK, svc.check(d, "jjkmod:limitless/blue", Mode.SURVIVAL, false, 0, true));
        d.energy = 400; // Blue costs 300; through Mimicry 450
        assertEquals(Check.NO_ENERGY, svc.check(d, "jjkmod:limitless/blue", Mode.SURVIVAL, false, 0, true));
    }

    // ------------------------------------------------------------------ forms, totems, restriction

    @Test
    void totemRulesFollowSpec() {
        Forms f = Forms.defaults();
        assertTrue(f.totemsAllowed(null), "normal player");
        assertTrue(f.totemsAllowed("sukuna"), "normal Sukuna");
        assertTrue(f.totemsAllowed("fox"), "Fox Spirit");
        assertFalse(f.totemsAllowed("heian"), "Heian Era");
        assertFalse(f.get("mahoraga").orElseThrow().major() == false, "Mahoraga classified major (D-041)");
    }

    @Test
    void foxStatsMatchSpec() {
        Forms.Form fox = Forms.defaults().get("fox").orElseThrow();
        assertEquals(3.0, fox.stats(Mode.SURVIVAL).speedMultiplier());
        assertEquals(1.75, fox.stats(Mode.HARDCORE).speedMultiplier());
        assertEquals(5.0, fox.stats(Mode.CREATIVE).speedMultiplier());
        assertEquals(8, fox.stats(Mode.SURVIVAL).jumpBlocks());
        assertEquals(4, fox.stats(Mode.HARDCORE).jumpBlocks());
        assertEquals(20, fox.stats(Mode.CREATIVE).jumpBlocks());
        assertEquals(1.0, fox.stats(Mode.SURVIVAL).fallReduction());
        assertEquals(0.5, fox.stats(Mode.HARDCORE).fallReduction());
        assertEquals(0, fox.duration(Mode.SURVIVAL), "unlimited");
        assertEquals(180, fox.duration(Mode.HARDCORE), "3 minutes");
        assertTrue(fox.nightVision());
        assertTrue(fox.blocksOtherTechniques());
    }

    @Test
    void restrictionStatsMatchSpecTable() {
        Forms f = Forms.defaults();
        Forms.Stats s = f.restriction(Mode.SURVIVAL), h = f.restriction(Mode.HARDCORE);
        assertEquals(2.5, s.speedMultiplier());
        assertEquals(1.75, h.speedMultiplier());
        assertEquals(4.0, s.attackMultiplier());
        assertEquals(2.5, h.attackMultiplier());
        assertEquals(6, s.jumpBlocks());
        assertEquals(4, h.jumpBlocks());
        assertEquals(60, 20 + s.extraHealth(), "30 hearts");
        assertEquals(30, 20 + h.extraHealth(), "15 hearts");
        assertEquals(0.9, s.fallReduction());
        assertEquals(0.5, h.fallReduction());
        assertEquals(30, f.restrictionCooldownSeconds(Mode.SURVIVAL));
        assertEquals(120, f.restrictionCooldownSeconds(Mode.HARDCORE));
        assertEquals(0, f.restrictionCooldownSeconds(Mode.CREATIVE));
    }

    @Test
    void jumpFormulaMatchesVanilla() {
        assertEquals(0.42, Forms.jumpStrengthFor(1.25), 0.01, "vanilla jump");
        assertTrue(Forms.jumpStrengthFor(8) > Forms.jumpStrengthFor(4));
    }

    // ------------------------------------------------------------------ adaptation and charges

    @Test
    void adaptationGrowsPerKindIsCappedAndDecays() {
        Adaptation a = new Adaptation();
        assertEquals(0, a.onHit("fire", 0, Mode.SURVIVAL, 1), 1e-9, "first hit: nothing learned yet");
        assertEquals(0.1, a.onHit("fire", 10, Mode.SURVIVAL, 1), 1e-9);
        for (int i = 0; i < 20; i++) a.onHit("fire", 20 + i, Mode.SURVIVAL, 1);
        assertEquals(0.6, a.resistance("fire"), 1e-9, "Survival cap: never invulnerable");
        assertEquals(0, a.resistance("magic"), "per damage kind");
        assertEquals(0, a.onHit("fire", 20 + Adaptation.DECAY_TICKS + 100, Mode.SURVIVAL, 1), 1e-9, "decays after a lull");
        Adaptation h = new Adaptation();
        for (int i = 0; i < 20; i++) h.onHit("x", i, Mode.HARDCORE, 2);
        assertEquals(0.4, h.resistance("x"), 1e-9);
    }

    @Test
    void hitChargesExpireAndCount() {
        HitCharges c = new HitCharges();
        assertEquals(1.0, c.consume(0, 1.0));
        c.grant(2, 100, 1.8);
        assertEquals(1.8, c.consume(10, 1.0));
        assertEquals(1, c.charges(10));
        assertEquals(1.0, c.consume(200, 1.0), "expired");
        assertEquals(0, c.charges(200));
    }
}
