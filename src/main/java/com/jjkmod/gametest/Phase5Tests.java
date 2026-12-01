package com.jjkmod.gametest;

import com.jjkmod.content.CursedSpirit;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.vessel.VesselRules;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerAbilities;
import com.jjkmod.server.ServerVessel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Phase 5a GameTests: Sukuna's fingers and the Vessel, cursed spirits and Finger Bearers. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase5Tests {
    private Phase5Tests() {}

    static final CursedEnergy.Mode SURVIVAL = CursedEnergy.Mode.SURVIVAL;

    private static ServerPlayer holdingFingers(GameTestHelper h, int count) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(6.5, 0, 6.5));
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.SUKUNA_FINGER.get(), count));
        return p;
    }

    static void acceptance(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 3);
        var out = ServerVessel.eat(p, SURVIVAL, () -> 0.0);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(out == VesselRules.Outcome.ACCEPTED, "not accepted: " + out);
        h.assertTrue(d.owned.contains(VesselRules.VESSEL) && d.fingers == 1, "vessel/fingers not saved");
        h.assertTrue(p.getMainHandItem().getCount() == 2, "finger not consumed");
        ServerVessel.eat(p, SURVIVAL, () -> 0.999);
        h.assertTrue(d.fingers == 2, "second finger not counted (immune after the first)");
        // Creative never removes the item.
        int before = p.getMainHandItem().getCount();
        ServerVessel.eat(p, CursedEnergy.Mode.CREATIVE, () -> 0.0);
        h.assertTrue(p.getMainHandItem().getCount() == before, "Creative consumed the finger");
        h.succeed();
    }

    static void rejectionAndExtraction(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 1);
        var out = ServerVessel.eat(p, SURVIVAL, () -> 0.999);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        h.assertTrue(out == VesselRules.Outcome.REJECTED && d.rejectionUntil > 0, "no rejection: " + out);
        var r = ServerVessel.extract(p);
        h.assertTrue(r == VesselRules.Rejection.EXTRACTED, "extraction failed: " + r);
        h.assertTrue(d.rejectionUntil == 0 && !d.owned.contains(VesselRules.VESSEL), "state wrong after extraction");
        h.assertTrue(p.hasEffect(MobEffects.WEAKNESS), "no temporary weakness");
        var drops = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                e -> e.getItem().is(ModContent.SUKUNA_FINGER.get()));
        h.assertTrue(!drops.isEmpty(), "the extracted finger wasn't dropped");
        drops.forEach(ItemEntity::discard);
        h.succeed();
    }

    static void missedCountdownKills(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 1);
        // The mock player has Creative abilities and never "finishes loading" its client, and both make vanilla treat it as
        // invulnerable. A real Survival player in the world has neither protection.
        p.getAbilities().invulnerable = false;
        p.connection.markClientLoaded();
        ServerVessel.eat(p, SURVIVAL, () -> 0.999);
        ServerVessel.failRejection(p, SURVIVAL);
        h.assertTrue(p.isDeadOrDying(), "a failed rejection must be fatal outside Creative (health=" + p.getHealth()
                + ", abilitiesInvulnerable=" + p.getAbilities().invulnerable + ", entityInvulnerable=" + p.isInvulnerable()
                + ", invulnerableToWither=" + p.isInvulnerableTo(p.level(), p.level().damageSources().wither())
                + ", invulnerableToKill=" + p.isInvulnerableTo(p.level(), p.level().damageSources().genericKill()) + ")");
        h.succeed();
    }

    static void overloadForcesSukuna(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 1);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.owned.add(VesselRules.VESSEL);
        d.equipped = VesselRules.VESSEL;
        d.fingers = 20;
        d.energy = 10000;
        var out = ServerVessel.eat(p, SURVIVAL, () -> 0.5);
        h.assertTrue(out == VesselRules.Outcome.OVERLOAD, "21st finger didn't overload: " + out);
        h.assertTrue("sukuna".equals(d.form) && d.overloadUntil > 0, "not forced into normal Sukuna");
        h.assertTrue(ServerAbilities.castAs(p, "jjkmod:sukunas_vessel/revert", SURVIVAL, false) == AbilityService.Check.OVERLOADED,
                "manual untransform allowed during overload");
        h.assertTrue(d.fingers == 20, "finger count went past 20");
        h.succeed();
    }

    static void fingerBearerDropsFinger(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 0);
        CursedSpirit fb = ModContent.FINGER_BEARER.get().create(p.level(), EntitySpawnReason.EVENT);
        fb.snapTo(p.getX(), p.getY(), p.getZ() + 3, 0f, 0f);
        fb.setGrade(1);
        fb.setNoAi(true);
        p.level().addFreshEntity(fb);
        h.assertTrue(fb.isFingerBearer() && fb.grade() == 1, "Finger Bearer isn't Grade 1");
        fb.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 10000f);
        h.runAfterDelay(2, () -> {
            var drops = p.level().getEntitiesOfClass(ItemEntity.class, fb.getBoundingBox().inflate(4),
                    e -> e.getItem().is(ModContent.SUKUNA_FINGER.get()));
            h.assertTrue(!drops.isEmpty(), "Finger Bearer didn't drop a finger");
            drops.forEach(ItemEntity::discard);
            h.succeed();
        });
    }

    static void curseKillGrantsCapacity(GameTestHelper h) {
        ServerPlayer p = holdingFingers(h, 0);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        CursedSpirit c = ModContent.CURSED_SPIRIT.get().create(p.level(), EntitySpawnReason.EVENT);
        c.snapTo(p.getX(), p.getY(), p.getZ() + 3, 0f, 0f);
        c.setGrade(3);
        c.setNoAi(true);
        p.level().addFreshEntity(c);
        h.assertTrue(c.getMaxHealth() > 20, "grade didn't scale health");
        c.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 10000f);
        h.assertTrue(Math.abs(d.earnedCapacity - 50) < 1e-6, "Grade 3 curse should give +50, got " + d.earnedCapacity);
        h.succeed();
    }
}
