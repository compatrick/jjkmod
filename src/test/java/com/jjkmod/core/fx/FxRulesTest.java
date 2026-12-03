package com.jjkmod.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FxRulesTest {

    @Test
    void presetsScaleParticlesButNeverRemoveACue() {
        assertEquals(60, FxRules.scaledCount(40, FxRules.Preset.CINEMATIC));
        assertEquals(40, FxRules.scaledCount(40, FxRules.Preset.HIGH));
        assertEquals(24, FxRules.scaledCount(40, FxRules.Preset.BALANCED));
        assertEquals(10, FxRules.scaledCount(40, FxRules.Preset.PERFORMANCE));
        assertEquals(1, FxRules.scaledCount(1, FxRules.Preset.PERFORMANCE), "a telegraph stays visible on Performance");
        assertEquals(0, FxRules.scaledCount(0, FxRules.Preset.CINEMATIC));
        assertEquals(FxRules.MAX_PER_BURST, FxRules.scaledCount(10_000, FxRules.Preset.CINEMATIC), "VR frame-time cap");
    }

    @Test
    void presetsCycleAndPrefsRoundTrip() {
        assertEquals(FxRules.Preset.CINEMATIC, FxRules.Preset.PERFORMANCE.next());
        FxRules.Prefs p = new FxRules.Prefs(FxRules.Preset.BALANCED, true);
        assertEquals(p, FxRules.Prefs.decode(p.encode()));
        assertEquals(FxRules.Prefs.DEFAULT, FxRules.Prefs.decode(null));
        assertEquals(FxRules.Preset.HIGH, FxRules.Prefs.decode("nonsense").preset(), "bad input falls back safely");
    }
}
