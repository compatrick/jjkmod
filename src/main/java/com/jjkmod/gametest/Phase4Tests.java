package com.jjkmod.gametest;

import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.AbilityEngine;
import com.jjkmod.server.ServerAbilities;
import com.jjkmod.server.TrainingManager;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;

/** Phase 4 GameTests: the real ability engine, forms, restriction, cursed tools and Creative awakening. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase4Tests {
    private Phase4Tests() {}

    static final CursedEnergy.Mode SURVIVAL = CursedEnergy.Mode.SURVIVAL;

    /** A mock player standing in this test's area facing +Z, owning and equipping {@code innate}. */
    private static ServerPlayer player(GameTestHelper h, String innate, double energy) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(6.5, 0, 3.5)); // middle of the 13x6x13 arena, facing +Z
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        p.setYHeadRot(0f);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.owned.add(innate);
        d.equipped = innate;
        d.energy = energy;
        return p;
    }

    private static Zombie dummy(GameTestHelper h, ServerPlayer p, double forward) {
        ServerLevel level = p.level();
        Zombie z = EntityType.ZOMBIE.create(level, EntitySpawnReason.EVENT);
        z.snapTo(p.getX(), p.getY(), p.getZ() + forward, 180f, 0f);
        z.setNoAi(true);
        z.setPersistenceRequired();
        level.addFreshEntity(z);
        return z;
    }

    static void projectileHits(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:limitless", 6000);
        Zombie z = dummy(h, p, 4);
        float before = z.getHealth();
        var r = ServerAbilities.castAs(p, "jjkmod:limitless/red", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "Red failed: " + r);
        h.runAfterDelay(30, () -> {
            h.assertTrue(z.getHealth() < before || !z.isAlive(), "Red's projectile didn't hit the dummy");
            z.discard();
            h.succeed();
        });
    }

    static void targetCostCooldown(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:shrine", 6000);
        Zombie z = dummy(h, p, 2.5);
        float before = z.getHealth();
        var r = ServerAbilities.castAs(p, "jjkmod:shrine/cleave", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "Cleave failed: " + r);
        h.assertTrue(z.getHealth() < before, "Cleave dealt no damage");
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(Math.abs(d.energy - 5600) < 1e-6, "Cleave should cost 400, energy " + d.energy);
        h.assertTrue(ServerAbilities.castAs(p, "jjkmod:shrine/cleave", SURVIVAL, false) == AbilityService.Check.COOLDOWN, "no cooldown");
        h.assertTrue(ServerAbilities.castAs(p, "jjkmod:limitless/blue", SURVIVAL, false) == AbilityService.Check.NOT_ACTIVE,
                "another innate's ability was castable");
        z.discard();
        // No target in sight: nothing happens and nothing is paid.
        ServerPlayer q = player(h, "jjkmod:shrine", 6000);
        q.snapTo(q.getX(), q.getY(), q.getZ(), 180f, -80f);
        var miss = ServerAbilities.castAs(q, "jjkmod:shrine/cleave", SURVIVAL, false);
        h.assertTrue(miss != AbilityService.Check.OK && q.getData(ModAttachments.PROGRESSION).energy == 6000, "paid without a target");
        h.succeed();
    }

    static void areaSparesAllies(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:tool_manipulation", 1000);
        Zombie enemy = dummy(h, p, 2);
        Zombie ally = dummy(h, p, -2);
        ally.addTag(AbilityEngine.ownerTag(p));
        float e0 = enemy.getHealth(), a0 = ally.getHealth();
        var r = ServerAbilities.castAs(p, "jjkmod:tool_manipulation/whirlwind", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "Whirlwind failed: " + r);
        h.assertTrue(enemy.getHealth() < e0, "enemy not hit");
        h.assertTrue(ally.getHealth() == a0, "own summon was hit");
        enemy.discard();
        ally.discard();
        h.succeed();
    }

    static void summonsExpire(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:cloning", 1000);
        var r = ServerAbilities.castAs(p, "jjkmod:cloning/clone", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "Clone failed: " + r);
        var box = p.getBoundingBox().inflate(6);
        int count = p.level().getEntitiesOfClass(Entity.class, box, e -> e.getTags().contains(AbilityEngine.SUMMON_TAG)).size();
        h.assertTrue(count == 2, "expected 2 clones, got " + count);
        h.runAfterDelay(20 * 20 + 20, () -> {
            int left = p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(12),
                    e -> e.getTags().contains(AbilityEngine.SUMMON_TAG)).size();
            h.assertTrue(left == 0, "clones outlived their 20 seconds: " + left);
            h.succeed();
        });
    }

    static void foxFormStats(GameTestHelper h) {
        ServerPlayer p = player(h, AbilityService.FOX, 6000);
        double speed0 = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        var r = ServerAbilities.castAs(p, "jjkmod:fox_spirit/fox_form", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "fox form failed: " + r);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue("fox".equals(d.form), "not in fox form");
        h.assertTrue(p.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed0 * 2.5, "fox speed not applied");
        h.assertTrue(p.getAttributeValue(Attributes.SCALE) < 0.6, "fox body not small");
        h.assertTrue(p.getAttributeValue(Attributes.JUMP_STRENGTH) > 0.9, "fox jump not applied");
        // Fox form blocks other techniques (not God).
        d.learned.add("jjkmod:reverse_cursed_technique");
        h.assertTrue(com.jjkmod.server.ServerTechniques.castAs(p, "jjkmod:reverse_cursed_technique", SURVIVAL)
                == com.jjkmod.core.technique.TechniqueService.CastCheck.FORM_BLOCKS, "fox form didn't block RCT");
        // Repeat the sign to change back: stats removed.
        ServerAbilities.castAs(p, "jjkmod:fox_spirit/fox_form", CursedEnergy.Mode.CREATIVE, false);
        h.assertTrue(d.form == null, "fox form didn't toggle off");
        h.assertTrue(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed0) < 1e-6, "speed not restored");
        h.succeed();
    }

    static void majorFormBlocksTotem(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:sukunas_vessel", 10000);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.form = "sukuna";
        var ok = new LivingUseTotemEvent(p, p.level().damageSources().generic(), new ItemStack(Items.TOTEM_OF_UNDYING), InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(ok);
        h.assertTrue(!ok.isCanceled(), "totem blocked in normal Sukuna (should be allowed)");
        d.form = "heian";
        var blocked = new LivingUseTotemEvent(p, p.level().damageSources().generic(), new ItemStack(Items.TOTEM_OF_UNDYING), InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(blocked);
        h.assertTrue(blocked.isCanceled(), "totem allowed in Heian form (must be disabled)");
        h.succeed();
    }

    static void restrictionSwitch(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:limitless", 4321);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(ServerAbilities.toggleRestriction(p), "couldn't enter restriction (mock player is Creative)");
        h.assertTrue(d.restricted, "not restricted");
        h.assertTrue(p.getMaxHealth() > 50, "restriction health not applied: " + p.getMaxHealth());
        h.assertTrue(ServerAbilities.castAs(p, "jjkmod:limitless/blue", SURVIVAL, false) == AbilityService.Check.RESTRICTED,
                "cursed technique allowed under Heavenly Restriction");
        h.assertTrue(d.energy == 4321, "energy changed by switching");
        h.assertTrue(ServerAbilities.toggleRestriction(p), "couldn't leave restriction");
        h.assertTrue(!d.restricted && Math.abs(p.getMaxHealth() - 20) < 1e-6, "stats not restored");
        h.assertTrue(d.energy == 4321, "energy not preserved across switching");
        h.succeed();
    }

    /** Creator decision D-043: Heavenly Restriction is unlocked by its scroll in Survival. */
    static void restrictionScrollUnlock(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:limitless", 1000);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(!ServerAbilities.toggleRestrictionAs(p, SURVIVAL), "entered restriction without the scroll");
        h.assertTrue(!d.restricted, "restricted without unlock");
        var r = ServerAbilities.useRestrictionScroll(p, false);
        h.assertTrue(r == com.jjkmod.core.spin.ProgressionService.RestrictionUnlock.UNLOCKED, "scroll didn't unlock: " + r);
        h.assertTrue(ServerAbilities.toggleRestrictionAs(p, SURVIVAL), "couldn't enter restriction after the scroll");
        h.assertTrue(d.restricted, "not restricted");
        h.assertTrue(ServerAbilities.useRestrictionScroll(p, false)
                == com.jjkmod.core.spin.ProgressionService.RestrictionUnlock.ALREADY_UNLOCKED, "second scroll would be wasted");
        h.succeed();
    }

    static void creativeAwakenGodAndRevoke(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:cloning", 1000);
        p.setGameMode(GameType.CREATIVE);
        ServerAbilities.handleRequest(p, "awaken", AbilityService.GOD);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(AbilityService.GOD.equals(d.creativeEquipped), "God not awakened");
        h.assertTrue(!d.owned.contains(AbilityService.GOD), "awakening leaked into legitimate progress");
        ServerAbilities.handleRequest(p, "channel", "jjkmod:shrine");
        h.assertTrue("jjkmod:shrine".equals(d.godChannel), "channel not set");
        h.assertTrue(ServerAbilities.castAs(p, "jjkmod:shrine/dismantle", CursedEnergy.Mode.CREATIVE, false) == AbilityService.Check.OK,
                "God couldn't channel Shrine");
        ServerAbilities.handleRequest(p, "awaken", "jjkmod:fox_spirit");
        h.assertTrue("jjkmod:fox_spirit".equals(d.creativeEquipped), "Fox not awakened");
        ServerAbilities.handleRequest(p, "awaken", AbilityService.GOD);
        p.setGameMode(GameType.SURVIVAL);
        h.assertTrue(d.creativeEquipped == null, "divine access survived leaving Creative");
        h.assertTrue(!d.creativeOwned.contains(AbilityService.GOD), "God must be re-awakened next time");
        h.assertTrue("jjkmod:cloning".equals(d.equipped), "legitimate innate not restored");
        h.succeed();
    }

    static void copyMimicry(GameTestHelper h) {
        ServerPlayer p = player(h, "jjkmod:copy", 6000);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        ServerAbilities.handleRequest(p, "set_copy", "jjkmod:limitless/blue");
        h.assertTrue(d.copySlot == null, "stored an ability from an unowned innate");
        d.owned.add("jjkmod:limitless");
        ServerAbilities.handleRequest(p, "set_copy", "jjkmod:limitless/blue");
        h.assertTrue("jjkmod:limitless/blue".equals(d.copySlot), "copy slot not set");
        var r = ServerAbilities.castAs(p, "jjkmod:copy/mimicry", SURVIVAL, false);
        h.assertTrue(r == AbilityService.Check.OK, "Mimicry failed: " + r);
        h.assertTrue(Math.abs(d.energy - (6000 - 450)) < 1e-6, "Mimicry should cost 1.5x Blue (450): " + d.energy);
        h.succeed();
    }

    static void spearCancelsInfinity(GameTestHelper h) {
        ServerPlayer gojo = player(h, "jjkmod:limitless", 6000);
        ServerAbilities.castAs(gojo, "jjkmod:limitless/infinity", SURVIVAL, false);
        h.assertTrue(ServerAbilities.infinityActive(gojo), "Infinity didn't activate");
        ServerPlayer toji = h.makeMockServerPlayerInLevel();
        toji.snapTo(gojo.getX(), gojo.getY(), gojo.getZ() - 1.5, 0f, 0f);
        toji.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.INVERTED_SPEAR.get()));
        toji.attack(gojo);
        h.assertTrue(!ServerAbilities.infinityActive(gojo), "Inverted Spear didn't cancel Infinity");
        h.succeed();
    }

    /** Spec 2.1: tailored tutorial for a new innate; completes once each ability is tried, then returns the player. */
    static void innateTutorialCompletes(GameTestHelper h) {
        TrainingManager.useDimensionForTests(Level.NETHER);
        ServerPlayer p = player(h, "jjkmod:cloning", 1000);
        ServerLevel home = p.level();
        var r = TrainingManager.startInnate(p, "jjkmod:cloning");
        if (r != TrainingManager.StartResult.OK) {
            TrainingManager.useDimensionForTests(null);
            h.fail("tutorial didn't start: " + r);
            return;
        }
        try {
            for (String a : new String[]{"jjkmod:cloning/clone", "jjkmod:cloning/clone_shift", "jjkmod:cloning/clone_barrage"}) {
                var c = ServerAbilities.castAs(p, a, SURVIVAL, false);
                h.assertTrue(c == AbilityService.Check.OK, a + " failed in practice: " + c);
            }
            h.assertTrue(p.getData(ModAttachments.PROGRESSION).energy == 1000, "practice spent energy");
        } catch (RuntimeException ex) {
            TrainingManager.useDimensionForTests(null);
            throw ex;
        }
        h.runAfterDelay(80, () -> {
            TrainingManager.useDimensionForTests(null);
            h.assertTrue(!TrainingManager.inSession(p), "tutorial didn't complete");
            h.assertTrue(p.level() == home, "player not returned after the tutorial");
            h.succeed();
        });
    }
}
