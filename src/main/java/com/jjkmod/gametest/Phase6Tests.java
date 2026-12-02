package com.jjkmod.gametest;

import com.jjkmod.core.domain.DomainClash;
import com.jjkmod.core.domain.DomainRoster;
import com.jjkmod.core.domain.DomainRules;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerDomains;
import com.jjkmod.server.ServerTechniques;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

/**
 * Phase 6 GameTests: domains, cooldowns, sure-hits, Simple Domain, clashes (grade, refinement, stability, Divine
 * Authority), cleanup and the Divine Sword. Tests run in parallel in neighbouring arenas, so each test lifts its
 * players to its own height band: domains from different tests never overlap.
 */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase6Tests {
    private Phase6Tests() {}

    static final CursedEnergy.Mode SURVIVAL = CursedEnergy.Mode.SURVIVAL;
    static final CursedEnergy.Mode CREATIVE = CursedEnergy.Mode.CREATIVE;

    private static ServerPlayer at(GameTestHelper h, int band, double dx) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 v = h.absoluteVec(new Vec3(6.5 + dx, 0, 6.5)).add(0, 60.0 * band, 0);
        p.snapTo(v.x, v.y, v.z, 0f, 0f);
        return p;
    }

    private static ProgressionData data(ServerPlayer p) {
        return p.getData(ModAttachments.PROGRESSION);
    }

    private static ServerDomains.Active domain(ServerPlayer p) {
        return ServerDomains.of(p).stream().findFirst().orElse(null);
    }

    static void costCooldownAndOneAtATime(GameTestHelper h) {
        ServerPlayer p = at(h, 1, 0);
        ProgressionData d = data(p);
        d.owned.add("jjkmod:limitless");
        d.equipped = "jjkmod:limitless";
        double max = com.jjkmod.server.ServerProgression.SERVICE.maxEnergy(d, false);
        d.energy = max;
        h.assertTrue(ServerDomains.castAs(p, "jjkmod:unlimited_void", SURVIVAL), "domain didn't expand");
        h.assertTrue(Math.abs(d.energy - (max - 2500)) < 1e-6, "should cost 2500, energy " + d.energy + " of " + max);
        h.assertTrue(!ServerDomains.castAs(p, "jjkmod:malevolent_shrine", SURVIVAL), "two domains at once outside Creative");
        ServerDomains.endAll(p, "dismissed");
        h.assertTrue(ServerDomains.of(p).isEmpty(), "domain not cleaned up");
        h.assertTrue(d.cooldowns.containsKey("domain:jjkmod:unlimited_void"), "cooldown didn't start when it ended");
        h.assertTrue(!ServerDomains.castAs(p, "jjkmod:unlimited_void", SURVIVAL), "recast during its cooldown");
        h.assertTrue(ServerDomains.castAs(p, "jjkmod:malevolent_shrine", SURVIVAL), "a different ready domain should work");
        ServerDomains.clearForTests(p);
        // The real cast path (ability + sign) reaches the domain too.
        d.creativeEquipped = "jjkmod:limitless";
        var check = com.jjkmod.server.ServerAbilities.castAs(p, "jjkmod:limitless/domain_unlimited_void", CREATIVE, false);
        h.assertTrue(check == com.jjkmod.core.ability.AbilityService.Check.OK && domain(p) != null, "ability cast didn't expand: " + check);
        ServerDomains.clearForTests(p);
        h.succeed();
    }

    static void sureHitAndSimpleDomain(GameTestHelper h) {
        ServerPlayer owner = at(h, 2, 0);
        ServerPlayer shielded = at(h, 2, 3);
        ServerPlayer exposed = at(h, 2, -3);
        data(shielded).learned.add(ServerTechniques.SIMPLE_DOMAIN);
        ServerTechniques.castAs(shielded, ServerTechniques.SIMPLE_DOMAIN, CREATIVE);
        h.assertTrue(ServerTechniques.isSimpleDomainActive(shielded), "Simple Domain didn't start");
        Zombie z = EntityType.ZOMBIE.create(h.getLevel(), EntitySpawnReason.EVENT);
        z.snapTo(owner.getX(), owner.getY(), owner.getZ() + 4, 0, 0);
        z.setNoAi(true);
        z.setNoGravity(true);
        h.getLevel().addFreshEntity(z);
        h.assertTrue(ServerDomains.castAs(owner, "jjkmod:unlimited_void", CREATIVE), "no domain");
        h.runAfterDelay(45, () -> {
            h.assertTrue(z.hasEffect(MobEffects.SLOWNESS), "sure-hit didn't land on a mob inside");
            h.assertTrue(exposed.hasEffect(MobEffects.SLOWNESS), "sure-hit didn't land on an unprotected player");
            h.assertTrue(!shielded.hasEffect(MobEffects.SLOWNESS), "Simple Domain didn't block the sure-hit");
            h.assertTrue(!owner.hasEffect(MobEffects.SLOWNESS), "the caster hit themselves");
            ServerDomains.clearForTests(owner);
            z.discard();
            h.succeed();
        });
    }

    /** Higher grade wins; the loser shatters; the winner resumes. */
    static void clashHigherGradeWins(GameTestHelper h) {
        ServerPlayer a = at(h, 3, -4);
        ServerPlayer b = at(h, 3, 4);
        Zombie z = EntityType.ZOMBIE.create(h.getLevel(), EntitySpawnReason.EVENT);
        z.snapTo(b.getX() + 4, b.getY(), b.getZ(), 0, 0);
        z.setNoAi(true);
        z.setNoGravity(true);
        h.getLevel().addFreshEntity(z);
        ServerDomains.castAs(a, "jjkmod:horizon_of_the_captivating_skandha", CREATIVE);
        ServerDomains.castAs(b, "jjkmod:unlimited_void", CREATIVE);
        h.assertTrue(domain(a).suspended() && domain(b).suspended(), "overlapping domains didn't clash");
        h.runAfterDelay(DomainClash.RESOLVE_TICKS - 5, () ->
                h.assertTrue(!z.hasEffect(MobEffects.SLOWNESS), "sure-hit effects must pause while the clash resolves"));
        h.runAfterDelay(DomainClash.RESOLVE_TICKS + 25, () -> {
            h.assertTrue(ServerDomains.of(a).isEmpty(), "the Grade 1 domain should shatter");
            h.assertTrue(domain(b) != null && !domain(b).suspended(), "the winner should take over");
            h.assertTrue(z.hasEffect(MobEffects.SLOWNESS), "the winner's sure-hit should resume");
            ServerDomains.clearForTests(b);
            z.discard();
            h.succeed();
        });
    }

    /** Same grade and refinement: a stability fight decided by damage to the casters. */
    static void tieBecomesStabilityFight(GameTestHelper h) {
        ServerPlayer a = at(h, 4, -4);
        ServerPlayer b = at(h, 4, 4);
        for (ServerPlayer p : new ServerPlayer[]{a, b}) {
            p.getAbilities().invulnerable = false;
            p.connection.markClientLoaded();
        }
        ServerDomains.castAs(a, "jjkmod:malevolent_shrine", CREATIVE);
        ServerDomains.castAs(b, "jjkmod:malevolent_shrine", CREATIVE);
        h.runAfterDelay(DomainClash.RESOLVE_TICKS + 3, () -> {
            h.assertTrue(domain(a) != null && domain(b) != null && domain(a).suspended(), "an exact tie shouldn't resolve on paper");
            for (int i = 0; i < 6 && !ServerDomains.of(a).isEmpty(); i++) {
                a.setHealth(a.getMaxHealth());
                a.invulnerableTime = 0;
                a.hurtServer(h.getLevel(), h.getLevel().damageSources().generic(), 10f);
            }
            h.assertTrue(ServerDomains.of(a).isEmpty(), "damage didn't shatter the weakened domain");
            h.assertTrue(domain(b) != null && !domain(b).suspended(), "the steadier caster should win");
            ServerDomains.clearForTests(b);
            h.succeed();
        });
    }

    /** Divine Authority: God's Grade 1 domain beats a Special one. */
    static void divineAuthority(GameTestHelper h) {
        ServerPlayer god = at(h, 5, -4);
        ServerPlayer gojo = at(h, 5, 4);
        data(god).creativeOwned.add(com.jjkmod.core.ability.AbilityService.GOD);
        data(god).creativeEquipped = com.jjkmod.core.ability.AbilityService.GOD;
        data(god).godChannel = "jjkmod:disaster_tides";
        ServerDomains.castAs(god, "jjkmod:horizon_of_the_captivating_skandha", CREATIVE);
        h.assertTrue(domain(god).grade() == DomainRoster.Grade.DIVINE, "God's domain isn't Divine Grade");
        ServerDomains.castAs(gojo, "jjkmod:unlimited_void", CREATIVE);
        h.runAfterDelay(DomainClash.RESOLVE_TICKS + 5, () -> {
            h.assertTrue(ServerDomains.of(gojo).isEmpty(), "Divine Authority should beat Unlimited Void");
            h.assertTrue(domain(god) != null, "God's domain should survive");
            ServerDomains.clearForTests(god);
            h.succeed();
        });
    }

    /** A caster who dies mid-clash forfeits: their domain ends, the cooldown starts, the other side takes over. */
    static void deathEndsDomainAndForfeitsClash(GameTestHelper h) {
        ServerPlayer a = at(h, 6, -4);
        ServerPlayer b = at(h, 6, 4);
        a.getAbilities().invulnerable = false;
        a.connection.markClientLoaded();
        ProgressionData d = data(a);
        d.owned.add("jjkmod:copy");
        d.equipped = "jjkmod:copy";
        d.energy = com.jjkmod.server.ServerProgression.SERVICE.maxEnergy(d, false);
        ServerDomains.castAs(a, "jjkmod:authentic_mutual_love", SURVIVAL);
        ServerDomains.castAs(b, "jjkmod:chimera_shadow_garden", CREATIVE);
        h.assertTrue(domain(b) != null && domain(b).suspended(), "no clash");
        a.kill(h.getLevel());
        h.assertTrue(ServerDomains.of(a).isEmpty(), "domain survived its caster's death");
        h.assertTrue(d.cooldowns.containsKey(DomainRules.cooldownKey(ServerDomains.ROSTER.get("jjkmod:authentic_mutual_love").orElseThrow())),
                "dying doesn't skip the cooldown");
        h.assertTrue(domain(b) != null && !domain(b).suspended(), "the survivor should win the clash");
        ServerDomains.clearForTests(b);
        h.succeed();
    }

    /** Throne of Eternity: the Divine Sword appears, channels techniques, and vanishes with the domain. */
    static void throneSword(GameTestHelper h) {
        ServerPlayer god = at(h, 7, 0);
        data(god).creativeOwned.add(com.jjkmod.core.ability.AbilityService.GOD);
        data(god).creativeEquipped = com.jjkmod.core.ability.AbilityService.GOD;
        var check = com.jjkmod.server.ServerAbilities.castAs(god, "jjkmod:god_of_jujutsu/domain_throne_of_eternity", CREATIVE, false);
        h.assertTrue(check == com.jjkmod.core.ability.AbilityService.Check.OK, "God couldn't cast the Throne: " + check);
        h.assertTrue(god.getMainHandItem().is(ModContent.DIVINE_SWORD.get()), "no Divine Sword in hand");
        h.assertTrue(ServerDomains.swordUseAs(god, CREATIVE), "sword technique failed");
        ServerDomains.endAll(god, "dismissed");
        boolean any = false;
        for (int i = 0; i < god.getInventory().getContainerSize(); i++) any |= god.getInventory().getItem(i).is(ModContent.DIVINE_SWORD.get());
        h.assertTrue(!any, "the Divine Sword outlived the Throne");
        h.assertTrue(!ServerDomains.swordUseAs(god, CREATIVE), "sword usable without the Throne");
        h.succeed();
    }
}
