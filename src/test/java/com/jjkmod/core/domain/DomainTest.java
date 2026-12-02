package com.jjkmod.core.domain;

import com.jjkmod.core.domain.DomainRoster.Domain;
import com.jjkmod.core.domain.DomainRoster.Grade;
import com.jjkmod.core.energy.CursedEnergy.Mode;
import com.jjkmod.core.spin.ProgressionData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DomainTest {
    static final DomainRoster R = DomainRoster.defaults();

    static Domain d(String id) {
        return R.get("jjkmod:" + id).orElseThrow();
    }

    @Test
    void specTableGradesAndRefinement() {
        assertEquals(Grade.DIVINE, d("throne_of_eternity").grade());
        assertEquals(100, d("throne_of_eternity").refinement());
        assertEquals(Grade.CALAMITY, d("enhanced_unlimited_void").grade());
        assertEquals(98, d("enhanced_unlimited_void").refinement());
        assertEquals(95, d("unlimited_void").refinement());
        assertEquals(93, d("malevolent_shrine").refinement());
        assertEquals(88, d("authentic_mutual_love").refinement());
        assertEquals(85, d("self_embodiment_of_perfection").refinement());
        assertEquals(80, d("coffin_of_the_iron_mountain").refinement());
        assertEquals(75, d("chimera_shadow_garden").refinement());
        assertEquals(Grade.GRADE_1, d("horizon_of_the_captivating_skandha").grade());
        assertEquals(70, d("horizon_of_the_captivating_skandha").refinement());
    }

    @Test
    void cooldownsAreIndependentPerDomainAndStartWhenItEnds() {
        ProgressionData p = new ProgressionData();
        p.energy = 10_000;
        Domain uv = d("unlimited_void"), ms = d("malevolent_shrine");
        assertEquals(0, DomainRules.cooldownTicks(Mode.CREATIVE));
        assertEquals(2400, DomainRules.cooldownTicks(Mode.SURVIVAL));
        assertEquals(6000, DomainRules.cooldownTicks(Mode.HARDCORE));
        assertEquals(DomainRules.Check.OK, DomainRules.check(p, uv, Mode.SURVIVAL, 0, 10_000, false, false));
        assertTrue(DomainRules.pay(p, uv, Mode.SURVIVAL, 10_000));
        assertEquals(7500, p.energy, 1e-9);
        assertEquals(DomainRules.Check.ALREADY_ACTIVE, DomainRules.check(p, ms, Mode.SURVIVAL, 10, 10_000, true, false),
                "one active domain at a time outside Creative");
        DomainRules.onEnded(p, uv, Mode.SURVIVAL, 600);
        assertEquals(DomainRules.Check.COOLDOWN, DomainRules.check(p, uv, Mode.SURVIVAL, 601, 10_000, false, false));
        assertEquals(DomainRules.Check.OK, DomainRules.check(p, ms, Mode.SURVIVAL, 601, 10_000, false, false),
                "a different ready domain can be cast after the previous one ends");
        p.equipped = "jjkmod:shrine"; // switching innate never resets a cooldown: it's keyed by domain
        assertEquals(DomainRules.Check.COOLDOWN, DomainRules.check(p, uv, Mode.SURVIVAL, 601, 10_000, false, false));
        assertEquals(DomainRules.Check.OK, DomainRules.check(p, uv, Mode.SURVIVAL, 600 + 2400, 10_000, false, false));
        assertEquals(DomainRules.Check.IN_CLASH, DomainRules.check(p, ms, Mode.CREATIVE, 0, 10_000, false, true),
                "never recast during an unresolved clash, even in Creative");
    }

    @Test
    void costsAndDurations() {
        Domain t = d("throne_of_eternity"), uv = d("unlimited_void");
        assertEquals(0, DomainRules.cost(t, Mode.CREATIVE, 10_000));
        assertEquals(5000, DomainRules.cost(t, Mode.SURVIVAL, 10_000), 1e-9);
        assertEquals(7500, DomainRules.cost(t, Mode.HARDCORE, 10_000), 1e-9);
        assertEquals(2500, DomainRules.cost(uv, Mode.SURVIVAL, 10_000), 1e-9);
        assertEquals(3125, DomainRules.cost(uv, Mode.HARDCORE, 10_000), 1e-9);
        assertEquals(1200, DomainRules.durationTicks(t, Mode.SURVIVAL));
        assertEquals(600, DomainRules.durationTicks(t, Mode.HARDCORE));
        assertEquals(-1, DomainRules.durationTicks(t, Mode.CREATIVE), "Creative unlimited");
        assertEquals(600, DomainRules.durationTicks(uv, Mode.SURVIVAL));
        ProgressionData poor = new ProgressionData();
        poor.energy = 100;
        assertEquals(DomainRules.Check.NO_ENERGY, DomainRules.check(poor, uv, Mode.SURVIVAL, 0, 10_000, false, false));
        assertFalse(DomainRules.pay(poor, uv, Mode.SURVIVAL, 10_000));
    }

    @Test
    void vesselShrineNeedsSukunaForm() {
        ProgressionData p = new ProgressionData();
        assertEquals(DomainRules.Check.FORM_REQUIRED, DomainRules.check(p, d("malevolent_shrine_vessel"), Mode.CREATIVE, 0, 1, false, false));
        p.form = "sukuna";
        assertEquals(DomainRules.Check.OK, DomainRules.check(p, d("malevolent_shrine_vessel"), Mode.CREATIVE, 0, 1, false, false));
    }

    @Test
    void clashGradeThenRefinementThenStability() {
        assertEquals(DomainClash.Side.A, DomainClash.compare(Grade.SPECIAL, 70, Grade.GRADE_1, 99), "grade beats refinement");
        assertEquals(DomainClash.Side.A, DomainClash.compare(Grade.SPECIAL, 95, Grade.SPECIAL, 93), "Unlimited Void beats Malevolent Shrine");
        assertNull(DomainClash.compare(Grade.SPECIAL, 80, Grade.SPECIAL, 80));
        DomainClash c = new DomainClash(Grade.SPECIAL, 93, Grade.SPECIAL, 95, 0);
        assertEquals(DomainClash.State.RESOLVING, c.tick(DomainClash.RESOLVE_TICKS - 1), "the realm is split while resolving");
        assertEquals(DomainClash.State.WON_B, c.tick(DomainClash.RESOLVE_TICKS));
        DomainClash tie = new DomainClash(Grade.SPECIAL, 88, Grade.SPECIAL, 88, 0);
        assertEquals(DomainClash.State.STABILITY, tie.tick(100));
        assertEquals(DomainClash.State.STABILITY, tie.onCasterDamaged(DomainClash.Side.A, 20));
        assertEquals(50, tie.stability(DomainClash.Side.A), 1e-9);
        assertEquals(DomainClash.State.WON_B, tie.onCasterDamaged(DomainClash.Side.A, 20), "damage weakens stability until it shatters");
        DomainClash quit = new DomainClash(Grade.GRADE_1, 1, Grade.DIVINE, 100, 0);
        assertEquals(DomainClash.State.WON_A, quit.forfeit(DomainClash.Side.B), "a caster who leaves forfeits");
    }

    @Test
    void divineAuthorityMakesGodsDomainsDivine() {
        Domain horizon = d("horizon_of_the_captivating_skandha");
        assertEquals(Grade.GRADE_1, DomainRules.effectiveGrade(horizon, false));
        assertEquals(Grade.DIVINE, DomainRules.effectiveGrade(horizon, true));
        // Always beats a lower grade; equal Divine clashes fall back to the original refinement.
        assertEquals(DomainClash.Side.A, DomainClash.compare(Grade.DIVINE, 70, Grade.CALAMITY, 98));
        assertEquals(DomainClash.Side.B, DomainClash.compare(Grade.DIVINE, 70, Grade.DIVINE, 95));
    }

    @Test
    void strongerDomainsWearDownSimpleDomainFaster() {
        assertTrue(DomainRules.simpleDomainDrainTicks(Grade.DIVINE) > DomainRules.simpleDomainDrainTicks(Grade.SPECIAL));
        assertTrue(DomainRules.simpleDomainDrainTicks(Grade.SPECIAL) > DomainRules.simpleDomainDrainTicks(Grade.GRADE_1));
    }
}
