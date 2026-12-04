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

    /** A domain spawns its visible set piece (kind and radius synced to clients) and removes it when it ends. */
    static void domainSetPieceFollowsTheDomain(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(6.5, 1, 6.5)).add(0, 0, 0);
        p.snapTo(at.x, at.y, at.z, 90f, 0f);
        var d = com.jjkmod.server.ServerProgression.data(p);
        d.owned.add("jjkmod:shrine");
        d.equipped = "jjkmod:shrine";
        d.energy = com.jjkmod.server.ServerProgression.SERVICE.maxEnergy(d, false);
        h.assertTrue(com.jjkmod.server.ServerDomains.castAs(p, "jjkmod:malevolent_shrine", com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL),
                "domain didn't expand");
        var piece = com.jjkmod.server.ServerDomains.pieceOf(p);
        h.assertTrue(piece != null && piece.isAlive(), "no set piece spawned");
        h.assertTrue("slash".equals(piece.kind()) && piece.radius() == 16f, "wrong piece: " + piece.kind() + " r=" + piece.radius());
        h.assertTrue(Math.abs(piece.getYRot() - 90f) < 0.01f, "piece should face the caster's way, yaw " + piece.getYRot());
        h.assertTrue(!piece.shouldBeSaved(), "set pieces must never be saved into the world");
        com.jjkmod.server.ServerDomains.endAll(p, "dismissed");
        h.assertTrue(piece.isRemoved(), "set piece not removed when the domain ended");
        h.succeed();
    }
}
