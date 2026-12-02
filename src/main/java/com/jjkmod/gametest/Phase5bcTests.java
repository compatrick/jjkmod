package com.jjkmod.gametest;

import com.jjkmod.content.DisasterCurse;
import com.jjkmod.content.MahoragaBoss;
import com.jjkmod.content.TojiBoss;
import com.jjkmod.content.world.JjkPiece;
import com.jjkmod.core.challenge.MahoragaRitual;
import com.jjkmod.core.challenge.TojiChallenge;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.mission.Missions;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.world.Blueprints;
import com.jjkmod.core.world.Grid;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerMahoraga;
import com.jjkmod.server.ServerMissions;
import com.jjkmod.server.ServerPurple;
import com.jjkmod.server.ServerTechniques;
import com.jjkmod.server.ServerToji;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Phase 5b/5c GameTests: structures and loot, missions, Disaster Curses, the Toji challenge, Mahoraga, 200% Purple. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase5bcTests {
    private Phase5bcTests() {}

    static final CursedEnergy.Mode SURVIVAL = CursedEnergy.Mode.SURVIVAL;

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(6.5, 0, 6.5));
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        return p;
    }

    /** Structures, structure sets and loot tables all load from the datapack. */
    static void worldgenDataLoads(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        for (String s : List.of("tokyo_jujutsu_high", "kyoto_jujutsu_high", "star_corridor", "yasohachi_bridge", "shibuya_station")) {
            var key = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("jjkmod", s));
            h.assertTrue(access.lookupOrThrow(Registries.STRUCTURE).get(key).isPresent(), "structure missing: " + s);
        }
        for (String s : List.of("jujutsu_high", "star_corridor", "yasohachi_bridge", "shibuya_station")) {
            var key = ResourceKey.create(Registries.STRUCTURE_SET, Identifier.fromNamespaceAndPath("jjkmod", s));
            h.assertTrue(access.lookupOrThrow(Registries.STRUCTURE_SET).get(key).isPresent(), "structure set missing: " + s);
        }
        ServerLevel level = h.getLevel();
        for (String t : List.of(Blueprints.LOOT_SCHOOL, Blueprints.LOOT_HIDDEN, Blueprints.LOOT_TOMB, Blueprints.LOOT_BRIDGE, Blueprints.LOOT_SHIBUYA)) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(t)));
            h.assertTrue(table != LootTable.EMPTY, "loot table missing: " + t);
        }
        // School chests: over many rolls, scrolls and fingers both appear (independent chances 60% / 15%).
        LootTable school = level.getServer().reloadableRegistries().getLootTable(
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(Blueprints.LOOT_SCHOOL)));
        boolean scroll = false, finger = false;
        for (int i = 0; i < 300 && !(scroll && finger); i++) {
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, h.absoluteVec(Vec3.ZERO))
                    .create(LootContextParamSets.CHEST);
            for (ItemStack s : school.getRandomItems(params)) {
                scroll |= s.getItem() instanceof com.jjkmod.content.TrainingScrollItem;
                finger |= s.is(ModContent.SUKUNA_FINGER.get());
            }
        }
        h.assertTrue(scroll && finger, "school loot never produced scrolls/fingers (scroll=" + scroll + ", finger=" + finger + ")");
        h.succeed();
    }

    /** A school placed from its blueprint: mission board, chests with loot tables, hidden cellar. */
    static void schoolPlacesBoardAndChests(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(BlockPos.ZERO).offset(3000, 0, 3000);
        JjkPiece piece = new JjkPiece(Blueprints.TOKYO, origin);
        piece.place(level, level.getRandom(), piece.getBoundingBox());
        Grid g = Blueprints.get(Blueprints.TOKYO);
        int boards = 0;
        for (int x = 0; x < g.w; x++) for (int y = 0; y < g.h; y++) for (int z = 0; z < g.d; z++) {
            if (Blueprints.MISSION_BOARD.equals(g.get(x, y, z))) {
                h.assertTrue(level.getBlockState(origin.offset(x, y, z)).is(ModContent.MISSION_BOARD.get()), "mission board not placed");
                boards++;
            }
        }
        h.assertTrue(boards == 1, "expected one board");
        for (Grid.Chest c : g.chests) {
            if (!(level.getBlockEntity(origin.offset(c.x(), c.y(), c.z())) instanceof ChestBlockEntity chest)) {
                h.fail("no chest at " + c);
                return;
            }
            h.assertTrue(chest.getLootTable() != null && chest.getLootTable().identifier().toString().equals(c.lootTable()),
                    "chest at " + c + " has loot table " + chest.getLootTable());
        }
        h.succeed();
    }

    static void missionAcceptSpawnComplete(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        // Not at a board: refused.
        h.assertTrue(ServerMissions.accept(p, "grade_4") != Missions.Accept.OK, "accepted without a mission board");
        var r = ServerMissions.acceptAt(p, "grade_4", 0, 30);
        h.assertTrue(r == Missions.Accept.OK && d.mission != null, "accept failed: " + r);
        h.assertTrue(!d.mission.spawned, "spawned before the owner reached the site");
        // Walk to the site: the encounter spawns.
        p.snapTo(d.mission.x + 0.5, d.mission.y, d.mission.z + 0.5, 0, 0);
        ServerMissions.spawnEncounter(p, d);
        String id = ServerMissions.encounter(p);
        var curses = h.getLevel().getEntitiesOfClass(com.jjkmod.content.CursedSpirit.class, p.getBoundingBox().inflate(16), e -> e.getTags().contains(id));
        h.assertTrue(curses.size() == 5, "expected 5 Grade 4 curses, got " + curses.size());
        double before = d.earnedCapacity;
        for (var c : curses) c.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 10000f);
        h.assertTrue(d.mission == null, "mission not completed");
        h.assertTrue(d.earnedCapacity - before >= 100 - 1e-6, "no mission capacity reward");
        h.assertTrue(d.missionReadyAt.containsKey("grade_4"), "no cooldown recorded");
        h.succeed();
    }

    static void missionCancelCleansUp(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        ServerMissions.acceptAt(p, "grade_2", Math.PI, 30);
        p.snapTo(d.mission.x + 0.5, d.mission.y, d.mission.z + 0.5, 0, 0);
        ServerMissions.spawnEncounter(p, d);
        String id = ServerMissions.encounter(p);
        var tagged = h.getLevel().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(net.minecraft.world.entity.Entity.class), e -> e.getTags().contains(id));
        h.assertTrue(tagged.size() == 5, "expected 3 curses + 2 villagers, got " + tagged.size());
        h.assertTrue(tagged.stream().filter(e -> e instanceof Villager).count() == 2, "villagers missing");
        ServerMissions.cancel(p);
        h.assertTrue(d.mission == null, "mission not cancelled");
        h.assertTrue(tagged.stream().allMatch(net.minecraft.world.entity.Entity::isRemoved), "mission entities left behind");
        h.succeed();
    }

    static void disasterCurseIsSpecialGrade(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        DisasterCurse jogo = ModContent.JOGO.get().create(h.getLevel(), EntitySpawnReason.EVENT);
        jogo.snapTo(p.getX() + 3, p.getY(), p.getZ(), 0, 0);
        jogo.setGrade(0);
        jogo.setNoAi(true);
        h.getLevel().addFreshEntity(jogo);
        h.assertTrue(jogo.grade() == 0 && jogo.fireImmune() && jogo.getMaxHealth() >= 150, "Jogo isn't a fire-immune Special Grade");
        // A mission curse ignores other players.
        com.jjkmod.content.Owners.set(jogo, java.util.UUID.randomUUID());
        h.assertTrue(!jogo.canAttack(p), "an owned curse targets an unrelated player");
        h.assertTrue(!jogo.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 5f), "an unrelated player hurt an owned curse");
        com.jjkmod.content.Owners.set(jogo, p.getUUID());
        jogo.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 100000f);
        h.assertTrue(Math.abs(d.earnedCapacity - 500) < 1e-6, "Special Grade curse should give +500, got " + d.earnedCapacity);
        h.succeed();
    }

    /** The whole Honored One challenge, Survival rules. */
    static void tojiChallengeFullFlow(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.owned.add(TojiChallenge.LIMITLESS);
        d.creativeEquipped = TojiChallenge.LIMITLESS; // the mock player is in Creative: its active innate
        ItemStack spear = new ItemStack(ModContent.INVERTED_SPEAR.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, spear);
        h.assertTrue(ServerToji.beginAs(p, p.getMainHandItem(), SURVIVAL), "challenge didn't start");
        h.assertTrue(p.getMainHandItem().isEmpty(), "spear not taken for the challenge");
        TojiChallenge c = ServerToji.challenge(p);
        h.assertTrue(c.stage() == TojiChallenge.Stage.TUTORIAL, "should start with the RCT lesson");
        TojiBoss toji = h.getLevel().getEntitiesOfClass(TojiBoss.class, p.getBoundingBox().inflate(20), e -> p.getUUID().equals(com.jjkmod.content.Owners.get(e))).stream().findFirst().orElse(null);
        h.assertTrue(toji != null && toji.isNoAi(), "Toji should wait during the lesson");
        h.assertTrue(Math.abs(toji.getMaxHealth() - 500) < 1e-3, "Survival Toji has 500 health");
        // RCT works without being learned and with no cost, inside the challenge.
        h.assertTrue(!d.learned.contains(ServerTechniques.RCT), "precondition");
        h.assertTrue(ServerTechniques.castAs(p, ServerTechniques.RCT, SURVIVAL) == com.jjkmod.core.technique.TechniqueService.CastCheck.OK, "RCT lesson cast refused");
        h.assertTrue(c.stage() == TojiChallenge.Stage.FIGHT && !toji.isNoAi(), "fight didn't start");
        // A huge hit can't kill him: it stops at half health and starts the scripted moment.
        for (int i = 0; i < 40 && c.stage() == TojiChallenge.Stage.FIGHT; i++) {
            toji.invulnerableTime = 0;
            toji.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 100000f); // he may dodge: try again
        }
        h.assertTrue(toji.isAlive(), "Toji died before the finisher");
        h.assertTrue(c.stage() == TojiChallenge.Stage.NEAR_DEATH, "near-death moment didn't start (stage " + c.stage() + ", hp " + toji.getHealth() + ")");
        h.assertTrue(p.getHealth() <= 1.01f, "scripted hit should leave half a heart");
        h.assertTrue(c.countdownLeft(h.getLevel().getServer().overworld().getGameTime()) > 0, "no countdown");
        ServerTechniques.castAs(p, ServerTechniques.RCT, SURVIVAL);
        h.assertTrue(c.stage() == TojiChallenge.Stage.AWAKENING && p.getHealth() >= p.getMaxHealth() - 0.01f, "RCT didn't heal into the awakening");
        h.runAfterDelay(TojiChallenge.AWAKENING_TICKS + 3, () -> {
            h.assertTrue(c.stage() == TojiChallenge.Stage.FINISHER, "no finisher stage: " + c.stage());
            // A miss: aim away. Then a hit: aim at Toji.
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, toji.position().add(0, 30, 0));
            ServerPurple.triggerAs(p, true, SURVIVAL);
            h.runAfterDelay(com.jjkmod.core.challenge.Purple200.TUTORIAL_CHARGE_TICKS + 2, () -> {
                ServerPurple.triggerAs(p, true, SURVIVAL);
                h.assertTrue(c.misses() == 1 && c.stage() == TojiChallenge.Stage.FINISHER, "a miss should allow a retry");
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, toji.position().add(0, toji.getBbHeight() / 2, 0));
                ServerPurple.triggerAs(p, true, SURVIVAL);
                h.runAfterDelay(com.jjkmod.core.challenge.Purple200.TUTORIAL_CHARGE_TICKS + 2, () -> {
                    ServerPurple.triggerAs(p, true, SURVIVAL);
                    h.assertTrue(!ServerToji.active(p), "challenge didn't end");
                    h.assertTrue(d.owned.contains(TojiChallenge.HONORED_ONE), "Honored One not unlocked");
                    h.assertTrue(p.getInventory().contains(new ItemStack(ModContent.INVERTED_SPEAR.get())), "spear not returned as the reward");
                    h.assertTrue(toji.isRemoved(), "Toji still there");
                    h.succeed();
                });
            });
        });
    }

    static void tojiAbortReturnsSpearWithoutDeath(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.creativeEquipped = TojiChallenge.LIMITLESS;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.INVERTED_SPEAR.get()));
        ServerToji.beginAs(p, p.getMainHandItem(), SURVIVAL);
        ServerToji.abort(p, "test");
        h.assertTrue(p.isAlive() && !ServerToji.active(p), "abort must not kill");
        h.assertTrue(p.getInventory().contains(new ItemStack(ModContent.INVERTED_SPEAR.get())), "spear lost on abort");
        h.assertTrue(h.getLevel().getEntitiesOfClass(TojiBoss.class, p.getBoundingBox().inflate(20), e -> p.getUUID().equals(com.jjkmod.content.Owners.get(e))).isEmpty(), "Toji left behind");
        // Entry needs Limitless.
        d.creativeEquipped = "jjkmod:ten_shadows";
        h.assertTrue(!ServerToji.canChannel(p, false), "entered without Limitless");
        h.succeed();
    }

    static void mahoragaRejectionThenFight(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.mahoragaRejections = 4; // Hardcore threshold is 5
        h.assertTrue(ServerMahoraga.startRitualAs(p, CursedEnergy.Mode.HARDCORE, () -> 0.99), "ritual didn't start");
        MahoragaBoss m = h.getLevel().getEntitiesOfClass(MahoragaBoss.class, p.getBoundingBox().inflate(10), e -> p.getUUID().equals(com.jjkmod.content.Owners.get(e))).stream().findFirst().orElse(null);
        h.assertTrue(m != null && !m.hostile() && m.isInvulnerable(), "Mahoraga should appear calm");
        var out = ServerMahoraga.decideNow(p);
        h.assertTrue(out == MahoragaRitual.Outcome.ENRAGED && m.hostile(), "fifth Hardcore rejection should anger Mahoraga: " + out);
        h.assertTrue(Math.abs(m.getMaxHealth() - 600) < 1e-3, "Hardcore Mahoraga has 600 health");
        // Adaptation: the same attack does less each time.
        var src = h.getLevel().damageSources().playerAttack(p);
        float h0 = m.getHealth();
        m.hurtServer(h.getLevel(), src, 20f);
        float first = h0 - m.getHealth();
        m.invulnerableTime = 0;
        float h1 = m.getHealth();
        m.hurtServer(h.getLevel(), src, 20f);
        m.invulnerableTime = 0;
        float h2 = m.getHealth();
        m.hurtServer(h.getLevel(), src, 20f);
        float third = h2 - m.getHealth();
        h.assertTrue(third < first, "no adaptation: first " + first + ", third " + third + " (second " + (h1 - h2) + ")");
        // Defeat: patience resets, +15% next time, no ownership.
        m.invulnerableTime = 0;
        m.hurtServer(h.getLevel(), h.getLevel().damageSources().magic(), 100000f);
        h.assertTrue(!ServerMahoraga.active(p), "ritual didn't end on defeat");
        h.assertTrue(d.mahoragaRejections == 0 && d.mahoragaBonus == 15, "defeat reward wrong");
        h.assertTrue(!d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION), "defeat must not grant ownership");
        h.succeed();
    }

    static void mahoragaCreativeNeverHostile(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        com.jjkmod.server.ServerSettings.get().mahoragaCreativeChance = 0;
        try {
            for (int i = 0; i < 3; i++) {
                ServerMahoraga.startRitualAs(p, CursedEnergy.Mode.CREATIVE, () -> 0.0);
                var out = ServerMahoraga.decideNow(p);
                h.assertTrue(out == MahoragaRitual.Outcome.REJECTED, "Creative at 0% should reject, got " + out);
            }
            h.assertTrue(h.getLevel().getEntitiesOfClass(MahoragaBoss.class, p.getBoundingBox().inflate(10), MahoragaBoss::hostile).isEmpty(),
                    "Creative angered Mahoraga");
            h.assertTrue(d.mahoragaRejections == 0, "Creative built patience");
        } finally {
            com.jjkmod.server.ServerSettings.get().mahoragaCreativeChance = null;
        }
        ServerMahoraga.startRitualAs(p, CursedEnergy.Mode.CREATIVE, () -> 0.0);
        h.assertTrue(ServerMahoraga.decideNow(p) == MahoragaRitual.Outcome.ACCEPTED, "Creative default 100% should accept");
        h.assertTrue(d.creativeOwned.contains(MahoragaRitual.DIVINE_ADAPTATION) && !d.owned.contains(MahoragaRitual.DIVINE_ADAPTATION),
                "Creative acceptance must stay a test unlock");
        h.succeed();
    }

    /** The real 200% Purple: needs the Honored One, pays 75% on release, starts a 5 min cooldown, queues a crater. */
    static void purple200CostAndCrater(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.creativeEquipped = "jjkmod:limitless";
        h.assertTrue(!ServerPurple.triggerAs(p, false, SURVIVAL), "charged without the Honored One");
        d.creativeEquipped = TojiChallenge.HONORED_ONE;
        d.owned.add(TojiChallenge.HONORED_ONE);
        d.equipped = TojiChallenge.HONORED_ONE; // Survival rules use the legitimate maximum
        double max = com.jjkmod.server.ServerProgression.SERVICE.maxEnergy(d, false);
        d.energy = max;
        h.assertTrue(ServerPurple.triggerAs(p, false, SURVIVAL), "charge didn't start");
        h.assertTrue(!ServerPurple.triggerAs(p, false, SURVIVAL), "released before the charge was full");
        h.assertTrue(Math.abs(d.energy - max) < 1e-6, "paid before release");
        com.jjkmod.server.ServerSettings.get().purpleTerrain = false; // keep the shared test world intact
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, p.position().add(0, -5, 1));
        h.runAfterDelay(com.jjkmod.core.challenge.Purple200.chargeTicks(SURVIVAL) + 2, () -> {
            try {
                h.assertTrue(ServerPurple.triggerAs(p, false, SURVIVAL), "release failed");
                h.assertTrue(Math.abs(d.energy - max * 0.25) < 1e-3, "should cost 75% of max: energy " + d.energy + " of " + max);
                h.assertTrue(d.cooldowns.containsKey(com.jjkmod.core.challenge.Purple200.ID), "no cooldown");
                h.assertTrue(!ServerPurple.triggerAs(p, false, SURVIVAL), "fired again during the cooldown");
                h.succeed();
            } finally {
                com.jjkmod.server.ServerSettings.get().purpleTerrain = null;
            }
        });
    }

    /** /jujutsu spinner guarantee: the real command, then a real server spin. */
    static void spinnerGuaranteeCommand(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        var server = h.getLevel().getServer();
        // Run as the player (every mock player shares one name, so select with @s).
        var src = p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER).withSuppressedOutput();
        String who = "@s";
        java.util.function.Function<String, String> run = cmd -> {
            try {
                server.getCommands().getDispatcher().execute(cmd, src);
                return null;
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                return e.getMessage();
            }
        };
        run.apply("jujutsu spinner guarantee " + who + " jjkmod:fox_spirit");
        h.assertTrue(d.guaranteedSpin == null, "a non-spinnable innate was accepted");
        String err = run.apply("jujutsu spinner guarantee " + who + " limitless");
        h.assertTrue("jjkmod:limitless".equals(d.guaranteedSpin), "guarantee not set: " + d.guaranteedSpin + " (" + err + ")");
        var out = com.jjkmod.server.ServerProgression.spin(p, false, () -> 0.999);
        h.assertTrue(out.innate().id().equals("jjkmod:limitless") && d.owned.contains("jjkmod:limitless"), "spin ignored the guarantee");
        h.assertTrue(d.guaranteedSpin == null, "guarantee not consumed");
        run.apply("jujutsu spinner guarantee " + who + " limitless");
        err = run.apply("jujutsu spinner clear " + who);
        h.assertTrue(d.guaranteedSpin == null, "clear didn't clear (" + err + ")");
        h.succeed();
    }
}
