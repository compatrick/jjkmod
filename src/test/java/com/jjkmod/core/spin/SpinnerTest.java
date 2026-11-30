package com.jjkmod.core.spin;

import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.innate.UnlockMethod;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpinnerTest {
    static final InnateRoster ROSTER = InnateRoster.defaults();

    /** Plays back scripted values, then repeats the last one. */
    static Rng scripted(double... values) {
        Deque<Double> q = new ArrayDeque<>();
        for (double v : values) q.add(v);
        double[] last = {values[values.length - 1]};
        return () -> q.isEmpty() ? last[0] : (last[0] = q.poll());
    }

    // ------------------------------------------------------------------ roster

    @Test
    void rosterMatchesSpec() {
        assertEquals(37, ROSTER.size());
        Map<Grade, Integer> expected = new EnumMap<>(Grade.class);
        expected.put(Grade.GRADE_4, 3);
        expected.put(Grade.GRADE_3, 4);
        expected.put(Grade.GRADE_2, 5);
        expected.put(Grade.GRADE_1, 8);
        expected.put(Grade.SPECIAL, 12);
        expected.put(Grade.CALAMITY, 3);
        expected.put(Grade.SIGNATURE, 1);
        expected.put(Grade.DIVINE, 1);
        for (Grade g : Grade.values()) assertEquals(expected.get(g), ROSTER.ofGrade(g).size(), g.name());
        assertTrue(ROSTER.get("jjkmod:comedian").isEmpty(), "Comedian is excluded by the spec");
    }

    @Test
    void onlyGrade4ThroughSpecialAreSpinnable() {
        for (Innate i : ROSTER.all()) {
            boolean expected = i.grade().ordinal() <= Grade.SPECIAL.ordinal();
            assertEquals(expected, i.spinnable(), i.id());
        }
        assertEquals(UnlockMethod.CHALLENGE, ROSTER.get("jjkmod:sukunas_vessel").orElseThrow().unlock());
        assertEquals(UnlockMethod.COMPLETION, ROSTER.get("jjkmod:god_of_jujutsu").orElseThrow().unlock());
    }

    @Test
    void rosterRejectsInconsistentData() {
        assertThrows(IllegalArgumentException.class, () -> new InnateRoster(List.of(
                new Innate("t:a", "A", Grade.CALAMITY, UnlockMethod.SPIN, "", 1))));
        assertThrows(IllegalArgumentException.class, () -> new InnateRoster(List.of(
                new Innate("t:a", "A", Grade.GRADE_4, UnlockMethod.SPIN, "", 1),
                new Innate("t:a", "B", Grade.GRADE_4, UnlockMethod.SPIN, "", 1))));
    }

    @Test
    void tierOddsAndCountsMatchSpecTable() {
        assertEquals(40, Grade.GRADE_4.spinWeight());
        assertEquals(30, Grade.GRADE_3.spinWeight());
        assertEquals(20, Grade.GRADE_2.spinWeight());
        assertEquals(9, Grade.GRADE_1.spinWeight());
        assertEquals(1, Grade.SPECIAL.spinWeight());
        assertEquals(100, SpinConfig.defaults().totalWeight(), 1e-9);
    }

    // ------------------------------------------------------------------ pity curve

    @Test
    void specialChanceCurve() {
        Spinner s = new Spinner(ROSTER, SpinConfig.defaults());
        assertEquals(0.01, s.specialChance(1), 1e-12);
        assertEquals(0.01, s.specialChance(50), 1e-12, "no boost through spin 50");
        assertTrue(s.specialChance(51) > 0.01, "soft pity starts after 50 failures");
        assertEquals(0.01 + 0.99 * 0.5, s.specialChance(75), 1e-12);
        assertEquals(1.0, s.specialChance(100), 1e-12, "guaranteed by spin 100");
        for (int n = 51; n < 100; n++) assertTrue(s.specialChance(n + 1) > s.specialChance(n));
    }

    @Test
    void hardPityGuaranteesSpecialEvenWithWorstLuck() {
        ProgressionService svc = new ProgressionService(ROSTER, SpinConfig.defaults());
        ProgressionData d = new ProgressionData();
        Rng unlucky = () -> 0.999999; // always the top of the range: never Special by chance
        for (int i = 1; i <= 99; i++) {
            var out = svc.spin(d, false, unlucky);
            assertNotEquals(Grade.SPECIAL, out.innate().grade(), "spin " + i);
            assertEquals(i, d.pity);
        }
        var hundredth = svc.spin(d, false, unlucky);
        assertEquals(Grade.SPECIAL, hundredth.innate().grade());
        assertTrue(hundredth.roll().hardPity());
        assertEquals(0, d.pity, "pity resets on Special");
        assertEquals(100, d.spins);
    }

    @Test
    void naturalSpecialResetsPity() {
        ProgressionService svc = new ProgressionService(ROSTER, SpinConfig.defaults());
        ProgressionData d = new ProgressionData();
        d.pity = 30;
        var out = svc.spin(d, false, scripted(0.005, 0.0)); // 0.005 < 1%: Special
        assertEquals(Grade.SPECIAL, out.innate().grade());
        assertFalse(out.roll().hardPity());
        assertEquals(0, d.pity);
    }

    @Test
    void hardPityTargetWeighting() {
        ProgressionService svc = new ProgressionService(ROSTER, SpinConfig.defaults());
        ProgressionData d = new ProgressionData();
        assertTrue(svc.setTarget(d, "jjkmod:limitless"));
        d.pity = 99;
        // tier roll (any, hard pity), target roll 0.59 < 0.60 -> target
        assertEquals("jjkmod:limitless", svc.spin(d, false, scripted(0.5, 0.59, 0.0)).innate().id());
        d.pity = 99;
        // target roll 0.61 -> another Special, never the target
        var other = svc.spin(d, false, scripted(0.5, 0.61, 0.0));
        assertEquals(Grade.SPECIAL, other.innate().grade());
        assertNotEquals("jjkmod:limitless", other.innate().id());
    }

    @Test
    void targetWeightingIsSixtyFortyStatistically() {
        Spinner s = new Spinner(ROSTER, SpinConfig.defaults());
        Rng rng = Rng.seeded(42);
        int hits = 0, n = 20000;
        for (int i = 0; i < n; i++) if (s.roll(99, "jjkmod:shrine", rng).innate().id().equals("jjkmod:shrine")) hits++;
        assertEquals(0.60, hits / (double) n, 0.02);
    }

    @Test
    void targetOnlyAppliesAtHardPity() {
        Spinner s = new Spinner(ROSTER, SpinConfig.defaults());
        Rng rng = Rng.seeded(7);
        Map<String, Integer> counts = new HashMap<>();
        int n = 24000;
        for (int i = 0; i < n; i++) {
            // First draw 0.0 forces a natural (non-pity) Special; the innate draw is random.
            Spinner.Roll r = s.roll(0, "jjkmod:shrine", seqThenRng(0.0, rng));
            assertEquals(Grade.SPECIAL, r.grade());
            assertFalse(r.targetBoost());
            counts.merge(r.innate().id(), 1, Integer::sum);
        }
        // Uniform over 12 Specials: ~1/12 each, the target is not favoured.
        assertEquals(12, counts.size());
        assertEquals(1.0 / 12, counts.get("jjkmod:shrine") / (double) n, 0.01);
    }

    private static Rng seqThenRng(double first, Rng rest) {
        boolean[] used = {false};
        return () -> {
            if (!used[0]) { used[0] = true; return first; }
            return rest.nextDouble();
        };
    }

    @Test
    void invalidTargetsRejected() {
        ProgressionService svc = new ProgressionService(ROSTER, SpinConfig.defaults());
        ProgressionData d = new ProgressionData();
        assertFalse(svc.setTarget(d, "jjkmod:cloning"), "not Special");
        assertFalse(svc.setTarget(d, "jjkmod:sukunas_vessel"), "Calamity is never a spin reward");
        assertFalse(svc.setTarget(d, "jjkmod:nope"));
        assertNull(d.pityTarget);
        assertTrue(svc.setTarget(d, null));
    }

    @Test
    void baseTierDistributionWithoutPity() {
        SpinConfig cfg = SpinConfig.defaults();
        cfg.softPityStart = 1_000_000;
        cfg.hardPity = 1_000_001;
        Spinner s = new Spinner(ROSTER, cfg);
        Rng rng = Rng.seeded(1234);
        Map<Grade, Integer> c = new EnumMap<>(Grade.class);
        int n = 200_000;
        for (int i = 0; i < n; i++) c.merge(s.roll(0, null, rng).grade(), 1, Integer::sum);
        assertEquals(0.40, c.get(Grade.GRADE_4) / (double) n, 0.005);
        assertEquals(0.30, c.get(Grade.GRADE_3) / (double) n, 0.005);
        assertEquals(0.20, c.get(Grade.GRADE_2) / (double) n, 0.005);
        assertEquals(0.09, c.get(Grade.GRADE_1) / (double) n, 0.003);
        assertEquals(0.01, c.get(Grade.SPECIAL) / (double) n, 0.001);
        assertFalse(c.containsKey(Grade.CALAMITY));
        assertFalse(c.containsKey(Grade.SIGNATURE));
        assertFalse(c.containsKey(Grade.DIVINE));
    }

    @Test
    void neverRollsNonSpinnableInnates() {
        Spinner s = new Spinner(ROSTER, SpinConfig.defaults());
        Rng rng = Rng.seeded(99);
        int pity = 0;
        for (int i = 0; i < 50_000; i++) {
            Spinner.Roll r = s.roll(pity, "jjkmod:limitless", rng);
            assertTrue(r.innate().spinnable(), r.innate().id());
            pity = r.grade() == Grade.SPECIAL ? 0 : pity + 1;
            assertTrue(pity < 100);
        }
    }
}
