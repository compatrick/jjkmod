package com.jjkmod.gametest;

import com.jjkmod.core.fx.FxRules;
import com.jjkmod.registry.ModSounds;
import com.jjkmod.server.Fx;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Phase 9 GameTests: per-player graphics presets, reduced flashes, the mod's sound events. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase9Tests {
    private Phase9Tests() {}

    static void presetsScaleParticlesPerPlayer(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        // Far above the other arenas, so no other test's players receive (and count) this burst.
        Vec3 at = h.absoluteVec(new Vec3(6.5, 0, 6.5)).add(0, 900, 0);
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        Fx.setPrefs(p, new FxRules.Prefs(FxRules.Preset.PERFORMANCE, false));
        int perf = Fx.send(h.getLevel(), ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 40, 0.1, 0.1, 0.1, 0);
        h.assertTrue(perf == 10, "Performance should get 10 of 40 particles, got " + perf);
        Fx.setPrefs(p, new FxRules.Prefs(FxRules.Preset.CINEMATIC, false));
        int cine = Fx.send(h.getLevel(), ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 40, 0.1, 0.1, 0.1, 0);
        h.assertTrue(cine == 60, "Cinematic should get 60 of 40, got " + cine);
        Fx.setPrefs(p, new FxRules.Prefs(FxRules.Preset.HIGH, true));
        int flash = Fx.send(h.getLevel(), ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), at.x, at.y + 1, at.z, 3, 0, 0, 0, 0);
        h.assertTrue(flash == 0, "reduced flashes must skip flash particles, sent " + flash);
        Fx.setPrefs(p, FxRules.Prefs.DEFAULT);
        h.succeed();
    }

    static void soundEventsRegistered(GameTestHelper h) {
        h.assertTrue(ModSounds.DOMAIN_EXPAND.isBound() && ModSounds.PURPLE_RELEASE.isBound() && ModSounds.GOD_AWAKENS.isBound(),
                "mod sound events not registered");
        h.succeed();
    }

    /** Form changes are mirrored (and broadcast with FormSync) so other players' clients can draw the Full God. */
    static void formMirroredForOtherClients(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        var d = com.jjkmod.server.ServerProgression.data(p);
        d.form = "god";
        h.assertTrue(com.jjkmod.server.ServerProgression.updateVisibleForm(p, d), "god form change not detected");
        h.assertTrue("god".equals(p.getData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM)), "god form not mirrored");
        h.assertFalse(com.jjkmod.server.ServerProgression.updateVisibleForm(p, d), "an unchanged form must not be re-sent");
        d.form = null;
        h.assertTrue(com.jjkmod.server.ServerProgression.updateVisibleForm(p, d), "return to human not detected");
        h.assertTrue("".equals(p.getData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM)), "human form not mirrored");
        h.succeed();
    }
}
