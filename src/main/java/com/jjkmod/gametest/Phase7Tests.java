package com.jjkmod.gametest;

import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.core.vessel.VesselRules;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerAbilities;
import com.jjkmod.server.ServerGod;
import com.jjkmod.server.ServerProgression;
import com.jjkmod.server.ServerVessel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Phase 7 GameTests: the legitimate God unlock, God stats, Fox Charm, Ascension, Full God cooldown. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase7Tests {
    private Phase7Tests() {}

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(6.5, 0, 6.5));
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        return p;
    }

    /** Everything legitimate except God itself. */
    private static void complete(ProgressionData d) {
        for (Innate i : InnateRoster.defaults().all()) if (!i.id().equals(GodRules.GOD)) d.owned.add(i.id());
        for (Technique t : TechniqueRoster.defaults().available()) d.learned.add(t.id());
        d.fingers = 20;
    }

    static void legitUnlockAndStats(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        complete(d);
        d.fingers = 19;
        h.assertTrue(!ServerGod.checkUnlockAs(p, false), "unlocked with 19 fingers");
        d.fingers = 20;
        h.assertTrue(ServerGod.checkUnlockAs(p, false), "didn't unlock with everything complete");
        h.assertTrue(d.owned.contains(GodRules.GOD), "God not owned");
        d.equipped = GodRules.GOD;
        ServerAbilities.applyStats(p, true);
        h.assertTrue(Math.abs(p.getMaxHealth() - 80) < 1e-3, "God should have 40 hearts, has " + p.getMaxHealth() / 2);
        d.equipped = "jjkmod:limitless";
        ServerAbilities.applyStats(p, true);
        h.assertTrue(Math.abs(p.getMaxHealth() - 20) < 1e-3, "God hearts must end when God is unequipped");
        h.succeed();
    }

    static void foxCharm(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(!ServerGod.useFoxCharmAs(p, true), "Creative already tests Fox: the charm must not be used up");
        h.assertTrue(!d.owned.contains(ServerGod.FOX), "Creative must not grant legitimate Fox");
        h.assertTrue(ServerGod.useFoxCharmAs(p, false), "charm didn't unlock Fox Spirit");
        h.assertTrue(d.owned.contains(ServerGod.FOX), "Fox Spirit not owned");
        h.assertTrue(!ServerGod.useFoxCharmAs(p, false), "second charm should be refused");
        h.succeed();
    }

    private static ServerPlayer god(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        complete(d);
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.SUKUNA_FINGER.get(), 3));
        return p;
    }

    static void divineAscension(GameTestHelper h) {
        ServerPlayer p = god(h);
        p.setGameMode(GameType.SURVIVAL);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        var out = ServerVessel.eat(p, CursedEnergy.Mode.SURVIVAL, () -> 0.5);
        h.assertTrue(out == VesselRules.Outcome.ASCENSION, "21st finger as God should ascend, got " + out);
        h.assertTrue("divine".equals(d.ascension), "Divine Ascension not recorded");
        h.assertTrue(d.overloadUntil == 0, "God's 21st finger must not overload");
        h.assertTrue(p.getMainHandItem().getCount() == 2, "the finger is eaten");
        h.assertTrue(p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "no Creative unless the server permits it");
        h.assertTrue(ServerVessel.eat(p, CursedEnergy.Mode.SURVIVAL, () -> 0.5) == VesselRules.Outcome.ASCENSION
                && "divine".equals(d.ascension), "a second finger replays, never stacks");
        h.succeed();
    }

    static void mortalAscensionHardcore(GameTestHelper h) {
        ServerPlayer p = god(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        double before = ServerProgression.SERVICE.maxEnergy(d, false);
        ServerVessel.eat(p, CursedEnergy.Mode.HARDCORE, () -> 0.5);
        h.assertTrue(GodRules.mortal(d), "Hardcore God should reach Mortal Ascension");
        h.assertTrue(ServerProgression.SERVICE.maxEnergy(d, false) > before, "Mortal Ascension should raise max energy");
        h.succeed();
    }

    static void creativeAscensionGivesNoCredit(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.creativeOwned.add(GodRules.GOD);
        d.creativeOwned.add(VesselRules.VESSEL);
        d.creativeEquipped = GodRules.GOD;
        d.creativeFingers = 20;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.SUKUNA_FINGER.get(), 1));
        var out = ServerVessel.eat(p, CursedEnergy.Mode.CREATIVE, () -> 0.5);
        h.assertTrue(out == VesselRules.Outcome.ASCENSION, "Creative God should see the Ascension scene, got " + out);
        h.assertTrue(d.ascension == null, "Creative must give no legitimate credit");
        h.assertTrue(p.getMainHandItem().getCount() == 1, "Creative never uses up fingers");
        h.succeed();
    }

    static void fullGodHardcoreCooldown(GameTestHelper h) {
        ServerPlayer p = god(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        String id = "jjkmod:god_of_jujutsu/full_god";
        var on = ServerAbilities.castAs(p, id, CursedEnergy.Mode.HARDCORE, false);
        h.assertTrue(on == com.jjkmod.core.ability.AbilityService.Check.OK && "god".equals(d.form), "Full God didn't start: " + on);
        ServerAbilities.castAs(p, id, CursedEnergy.Mode.HARDCORE, false);
        h.assertTrue(d.form == null, "Full God didn't end");
        h.assertTrue(d.cooldowns.containsKey(id), "Hardcore: an early exit must start the 3 min cooldown");
        h.assertTrue(ServerAbilities.castAs(p, id, CursedEnergy.Mode.HARDCORE, false)
                == com.jjkmod.core.ability.AbilityService.Check.COOLDOWN, "recast during the cooldown");
        h.succeed();
    }

    /** User report: stuck in fox form. The menu's End transformation always works (except during overload). */
    static void endTransformationButton(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.creativeOwned.add(ServerGod.FOX);
        d.creativeEquipped = ServerGod.FOX;
        var on = ServerAbilities.castAs(p, "jjkmod:fox_spirit/fox_form", CursedEnergy.Mode.CREATIVE, false);
        h.assertTrue(on == com.jjkmod.core.ability.AbilityService.Check.OK && "fox".equals(d.form), "fox form didn't start: " + on);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 300, 0));
        h.assertTrue(ServerAbilities.revertForm(p) && d.form == null, "End transformation didn't return to human");
        h.assertTrue(!p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), "fox night vision should end with the form");
        var scale = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        h.assertTrue(scale != null && Math.abs(scale.getValue() - 1.0) < 1e-6, "still fox-sized: scale " + (scale == null ? -1 : scale.getValue()));
        d.form = "sukuna";
        d.overloadUntil = h.getLevel().getServer().overworld().getGameTime() + 1000;
        h.assertTrue(!ServerAbilities.revertForm(p) && "sukuna".equals(d.form), "overload must not be escapable");
        d.overloadUntil = 0;
        h.succeed();
    }

    /** User request: God progress in Creative awakens a Creative-only God. */
    static void creativeProgressAwakensCreativeGod(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        for (Innate i : InnateRoster.defaults().all()) if (!i.id().equals(GodRules.GOD)) d.creativeOwned.add(i.id());
        for (Technique t : TechniqueRoster.defaults().available()) d.creativeLearned.add(t.id());
        d.creativeFingers = 20;
        h.assertTrue(ServerGod.checkUnlockAs(p, true), "Creative progress should awaken the Creative God");
        h.assertTrue(d.creativeOwned.contains(GodRules.GOD) && GodRules.GOD.equals(d.creativeEquipped), "not awakened/equipped");
        h.assertTrue(!d.owned.contains(GodRules.GOD), "never legitimate");
        h.succeed();
    }
}
