package com.jjkmod.core.spin;

import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuaranteedSpinTest {
    private final ProgressionService svc = new ProgressionService(InnateRoster.defaults(), SpinConfig.defaults());
    /** A roll that would never pick a Special Grade on its own. */
    private static final Rng HIGH = () -> 0.999;

    private String someSpinnable(Grade g) {
        return InnateRoster.defaults().ofGrade(g).stream().filter(Innate::spinnable).findFirst().orElseThrow().id();
    }

    @Test
    void nextSpinLandsOnTheGuaranteedInnateOnce() {
        ProgressionData d = new ProgressionData();
        String special = someSpinnable(Grade.SPECIAL);
        assertEquals(ProgressionService.GuaranteeResult.OK, svc.guaranteeNextSpin(d, special));
        var out = svc.spin(d, false, HIGH);
        assertEquals(special, out.innate().id());
        assertTrue(d.owned.contains(special));
        assertEquals(0, d.pity, "a guaranteed Special resets pity like any Special");
        assertNull(d.guaranteedSpin, "one use only");
        var next = svc.spin(d, false, HIGH);
        assertNotEquals(Grade.SPECIAL, next.roll().grade(), "normal odds resume");
    }

    @Test
    void nonSpecialGuaranteeCountsTowardPity() {
        ProgressionData d = new ProgressionData();
        d.pity = 7;
        String common = InnateRoster.defaults().all().stream().filter(Innate::spinnable)
                .filter(i -> i.grade() != Grade.SPECIAL).findFirst().orElseThrow().id();
        svc.guaranteeNextSpin(d, common);
        assertEquals(common, svc.spin(d, false, HIGH).innate().id());
        assertEquals(8, d.pity);
    }

    @Test
    void creativeSpinUsesItAsTestStateOnly() {
        ProgressionData d = new ProgressionData();
        String special = someSpinnable(Grade.SPECIAL);
        svc.guaranteeNextSpin(d, special);
        assertEquals(special, svc.spin(d, true, HIGH).innate().id());
        assertTrue(d.creativeOwned.contains(special));
        assertFalse(d.owned.contains(special), "no creative contamination");
        assertNull(d.guaranteedSpin);
    }

    @Test
    void challengeAndUnknownInnatesAreRefused() {
        ProgressionData d = new ProgressionData();
        assertEquals(ProgressionService.GuaranteeResult.UNKNOWN, svc.guaranteeNextSpin(d, "jjkmod:nope"));
        String calamity = InnateRoster.defaults().all().stream().filter(i -> !i.spinnable()).findFirst().orElseThrow().id();
        assertEquals(ProgressionService.GuaranteeResult.NOT_SPINNABLE, svc.guaranteeNextSpin(d, calamity));
        assertNull(d.guaranteedSpin);
    }

    @Test
    void pendingGuaranteeSurvivesSaveAndLoad() {
        ProgressionData d = new ProgressionData();
        String special = someSpinnable(Grade.SPECIAL);
        svc.guaranteeNextSpin(d, special);
        assertEquals(special, ProgressionJson.fromJson(ProgressionJson.toJson(d)).guaranteedSpin);
        assertNull(ProgressionJson.fromJson("{\"schemaVersion\":6}").guaranteedSpin);
    }
}
