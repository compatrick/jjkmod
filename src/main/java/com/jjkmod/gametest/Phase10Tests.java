package com.jjkmod.gametest;

import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import com.jjkmod.server.ServerAbilities;
import com.jjkmod.server.ServerProgression;
import com.jjkmod.server.ServerPurple;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.concurrent.atomic.AtomicInteger;

/** Phase 10 (multiplayer and release): packet and permission hardening, and blast performance. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase10Tests {
    private Phase10Tests() {}

    static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.connection.markClientLoaded();
        return p;
    }

    /** A flood of requests is cut to the burst; a fresh player isn't affected by someone else's flood. */
    static void requestFloodIsRateLimited(GameTestHelper h) {
        ServerPlayer p = player(h);
        AtomicInteger ran = new AtomicInteger();
        for (int i = 0; i < 200; i++) ServerProgression.receive(p, "ability:cast", ran::incrementAndGet);
        h.assertTrue(ran.get() == ServerProgression.REQUEST_BURST, "flood not limited: " + ran.get() + " of 200 ran");
        AtomicInteger other = new AtomicInteger();
        ServerProgression.receive(p, "spin", other::incrementAndGet);
        h.assertTrue(other.get() == 1, "a different request kind has its own budget");
        h.succeed();
    }

    /** Dead (or spectating) players can't act; display preferences still get through. */
    static void deadPlayersCannotAct(GameTestHelper h) {
        ServerPlayer p = player(h);
        p.setHealth(0f);
        AtomicInteger ran = new AtomicInteger();
        h.assertFalse(ServerProgression.receive(p, "ability:cast", ran::incrementAndGet), "a dead player cast");
        h.assertFalse(ServerProgression.receive(p, "spin", ran::incrementAndGet), "a dead player spun");
        h.assertTrue(ServerProgression.receive(p, "ability:fx_prefs", ran::incrementAndGet), "preferences must still apply");
        h.assertTrue(ran.get() == 1, "only the preference request ran");
        h.succeed();
    }

    /** Requests a modified client could forge change nothing they shouldn't (and never throw). */
    static void forgedRequestsAreHarmless(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = ServerProgression.data(p);
        // God channels without God equipped.
        ServerAbilities.handleRequest(p, "channel", "jjkmod:limitless");
        ServerAbilities.handleRequest(p, "channel_off", "jjkmod:limitless");
        h.assertTrue(d.godChannel == null && d.godChannelOff == null, "channel set without God equipped");
        // Awakening anything but God/Fox, or garbage.
        ServerAbilities.handleRequest(p, "awaken", "jjkmod:limitless");
        ServerAbilities.handleRequest(p, "awaken", "\u0000../../etc/passwd");
        h.assertFalse(d.creativeOwned.contains("jjkmod:limitless") || d.owned.contains("jjkmod:limitless"), "awakened a non-awakenable innate");
        // Garbage ids, unknown actions, absurd arguments.
        ServerAbilities.handleRequest(p, "cast", "jjkmod:does_not_exist");
        ServerAbilities.handleRequest(p, "cast", "");
        ServerAbilities.handleRequest(p, "set_copy", "minecraft:diamond");
        ServerAbilities.handleRequest(p, "mission_accept", "{\"grade\":\"calamity\"}");
        ServerAbilities.handleRequest(p, "fx_prefs", "NOT-A-PRESET;;;");
        ServerAbilities.handleRequest(p, "no_such_action", "x");
        h.assertTrue(d.copySlot == null, "stored an invalid id in the Copy slot");
        h.assertTrue(d.mission == null, "accepted a forged mission");
        h.assertTrue(d.owned.isEmpty(), "a forged request granted an innate");
        h.succeed();
    }

    /** Oversized strings are refused by the codecs in both directions, before any handler sees them. */
    static void oversizedPacketsAreRefused(GameTestHelper h) {
        ByteBuf out = Unpooled.buffer();
        boolean encodeRefused = false;
        try {
            Payloads.AbilityRequest.CODEC.encode(out, new Payloads.AbilityRequest("cast", "x".repeat(5000)));
        } catch (RuntimeException e) {
            encodeRefused = true;
        }
        h.assertTrue(encodeRefused, "a 5000-character argument was encoded");
        // A hand-crafted packet from a modified client: a valid action and a 5000-character argument.
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.buffer());
        in.writeUtf("cast", 32767);
        in.writeUtf("x".repeat(5000), 32767);
        boolean decodeRefused = false;
        try {
            Payloads.AbilityRequest.CODEC.decode(in);
        } catch (RuntimeException e) {
            decodeRefused = true;
        }
        h.assertTrue(decodeRefused, "a 5000-character argument was decoded");
        h.succeed();
    }

    /** Every /jujutsu admin command needs operator (game master) permission. */
    static void adminCommandsNeedOperator(GameTestHelper h) {
        ServerPlayer p = player(h);
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var plain = p.createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS).withSuppressedOutput();
        for (String cmd : new String[]{"jujutsu energy fill @s", "jujutsu progression reset @s", "jujutsu purple terrain false",
                "jujutsu spinner guarantee @s jjkmod:limitless", "jujutsu god ascension_creative true"}) {
            boolean refused;
            try {
                dispatcher.execute(cmd, plain);
                refused = false;
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                refused = true;
            }
            h.assertTrue(refused, "a non-operator ran: /" + cmd);
        }
        var op = p.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput();
        try {
            int r = dispatcher.execute("jujutsu energy fill @s", op);
            h.assertTrue(r > 0, "an operator's command did nothing");
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException("an operator was refused: " + e.getMessage());
        }
        h.succeed();
    }

    /**
     * Spec 21 exit test: performance under 50-block blasts. A radius-50 crater (over a million cells) is carved through
     * a solid stone ball far from the other tests. No tick may spend much more than the per-tick time budget on it, it
     * must spread over several ticks, and it must finish and remove the stone.
     */
    static void fiftyBlockBlastStaysWithinTickBudget(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        BlockPos center = new BlockPos(o.getX() + 4000, 120, o.getZ() + 4000);
        int cx = center.getX() >> 4, cz = center.getZ() >> 4;
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.setChunkForced(cx + x, cz + z, true);
        int ball = 20;
        var stone = Blocks.STONE.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -ball; x <= ball; x++) for (int y = -ball; y <= ball; y++) for (int z = -ball; z <= ball; z++) {
            if (x * x + y * y + z * z <= ball * ball) level.setBlock(m.set(center.getX() + x, center.getY() + y, center.getZ() + z), stone, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        ServerPurple.takeMaxCarveNanos();
        ServerPurple.queueCrater(level, center, 50, java.util.UUID.randomUUID());
        long budgetNanos = com.jjkmod.server.ServerSettings.purpleMillisPerTick() * 1_000_000L;
        h.succeedWhen(() -> {
            BlockPos[] probes = {center, center.offset(ball - 1, 0, 0), center.offset(0, -(ball - 1), 0), center.offset(0, 0, -(ball - 1)), center.offset(-10, 10, 10)};
            for (BlockPos q : probes) h.assertTrue(level.getBlockState(q).isAir(), "stone still at " + q);
            int ticks = ServerPurple.carveTicks();
            long worst = ServerPurple.takeMaxCarveNanos();
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) level.setChunkForced(cx + x, cz + z, false);
            h.assertTrue(worst < budgetNanos * 2 + 5_000_000L, "a carve tick took " + worst / 1_000_000.0 + " ms (budget " + budgetNanos / 1_000_000 + " ms)");
            com.jjkmod.JjkMod.LOGGER.info("50-block blast: {} carve ticks, worst {} ms", ticks, String.format("%.2f", worst / 1_000_000.0));
            h.assertTrue(ticks >= 5, "a million-cell crater should be spread over many ticks, took " + ticks);
        });
    }

    // ------------------------------------------------------------------ advancements (spec 19)

    static boolean done(ServerPlayer p, String name) {
        var holder = p.level().getServer().getAdvancements().get(com.jjkmod.server.ServerAdvancements.id(name));
        if (holder == null) throw new IllegalStateException("advancement not loaded: " + name);
        return p.getAdvancements().getOrStartProgress(holder).isDone();
    }

    /** All advancements load from the datapack; moment awards work outside Creative and never in Creative. */
    static void advancementsLoadAndAward(GameTestHelper h) {
        ServerPlayer p = player(h);
        for (String name : com.jjkmod.core.advancement.AdvancementRules.ALL.keySet()) {
            h.assertTrue(p.level().getServer().getAdvancements().get(com.jjkmod.server.ServerAdvancements.id(name)) != null, "not loaded: " + name);
        }
        h.assertFalse(com.jjkmod.server.ServerAdvancements.awardAs(p, "black_flash", com.jjkmod.core.energy.CursedEnergy.Mode.CREATIVE), "Creative qualified");
        h.assertFalse(done(p, "black_flash"), "Creative awarded Black Flash");
        h.assertTrue(com.jjkmod.server.ServerAdvancements.awardAs(p, "black_flash", com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL), "not awarded");
        h.assertTrue(done(p, "black_flash"), "Black Flash not completed");
        h.succeed();
    }

    /** State advancements follow the earned profile: a Creative God awards nothing; an earned vessel with 3 fingers does. */
    static void stateAdvancementsFollowEarnedProgress(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = ServerProgression.data(p);
        d.creativeOwned.add(com.jjkmod.core.advancement.AdvancementRules.GOD);
        com.jjkmod.server.ServerAdvancements.checkState(p);
        h.assertFalse(done(p, "you_have_awakened_me") || done(p, "awakening"), "Creative progress qualified");
        d.owned.add(com.jjkmod.core.advancement.AdvancementRules.VESSEL);
        d.fingers = 3;
        com.jjkmod.server.ServerAdvancements.checkState(p);
        h.assertTrue(done(p, "awakening") && done(p, "the_vessel") && done(p, "cursed_trinity"), "earned progress not awarded");
        h.assertFalse(done(p, "king_of_curses"), "King of Curses needs 20 fingers");
        h.succeed();
    }

    /** "Natural Talent" only counts signs for things the player has earned. */
    static void signAdvancementNeedsEarnedTechnique(GameTestHelper h) {
        ServerPlayer p = player(h);
        ProgressionData d = ServerProgression.data(p);
        var survival = com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL;
        h.assertFalse(com.jjkmod.server.ServerAdvancements.onSignAs(p, ServerTechniquesIds.RCT, survival), "unlearned sign counted");
        d.learned.add(ServerTechniquesIds.RCT);
        h.assertTrue(com.jjkmod.server.ServerAdvancements.onSignAs(p, ServerTechniquesIds.RCT, survival), "learned sign didn't count");
        h.assertTrue(done(p, "natural_talent"), "Natural Talent not completed");
        h.succeed();
    }

    static final class ServerTechniquesIds {
        static final String RCT = com.jjkmod.server.ServerTechniques.RCT;
    }

    // ------------------------------------------------------------------ Binding Vows (spec 18)

    /**
     * Glass Cannon in Survival: max health halves and health is clamped; breaking too early is refused; breaking later
     * drains energy, restores max health WITHOUT healing, and blocks a new vow.
     */
    static void glassCannonCostsCannotBeDodged(GameTestHelper h) {
        ServerPlayer p = player(h);
        var survival = com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL;
        ProgressionData d = ServerProgression.data(p);
        d.vowsKnown.add("glass_cannon");
        d.vowsKnown.add("last_stand");
        float fullMax = p.getMaxHealth();
        p.setHealth(fullMax);
        h.assertTrue(com.jjkmod.server.ServerVows.swearAs(p, "glass_cannon", survival) == com.jjkmod.core.vow.VowRules.Result.OK, "swear failed");
        h.assertTrue(Math.abs(p.getMaxHealth() - fullMax / 2) < 0.01, "max health not halved: " + p.getMaxHealth());
        h.assertTrue(p.getHealth() <= p.getMaxHealth() + 0.01, "health above the new max");
        h.assertTrue(Math.abs(com.jjkmod.server.ServerVows.damageMultiplier(p, survival) - 1.3) < 1e-6, "no damage bonus");
        h.assertTrue(com.jjkmod.server.ServerVows.breakAs(p, "glass_cannon", survival) == com.jjkmod.core.vow.VowRules.Result.TOO_SOON, "broke too early");
        // Pretend the vow was sworn long ago.
        d.vowSince.put("glass_cannon", -com.jjkmod.core.vow.VowRules.MIN_HOLD_TICKS * 2);
        d.energy = 1000;
        float before = p.getHealth();
        h.assertTrue(com.jjkmod.server.ServerVows.breakAs(p, "glass_cannon", survival) == com.jjkmod.core.vow.VowRules.Result.OK, "break failed");
        h.assertTrue(Math.abs(p.getMaxHealth() - fullMax) < 0.01, "max health not restored");
        h.assertTrue(p.getHealth() <= before + 0.01, "breaking a vow healed the player");
        h.assertTrue(d.energy == 0, "breaking didn't drain energy");
        h.assertTrue(com.jjkmod.server.ServerVows.swearAs(p, "last_stand", survival) == com.jjkmod.core.vow.VowRules.Result.LOCKED, "no lock after breaking");
        h.succeed();
    }

    /** Last Stand forbids RCT; Energy Sacrifice raises capacity; Creative vows stay separate. */
    static void vowEffectsApply(GameTestHelper h) {
        ServerPlayer p = player(h);
        var survival = com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL;
        ProgressionData d = ServerProgression.data(p);
        d.owned.add("jjkmod:limitless");
        d.equipped = "jjkmod:limitless";
        d.learned.add(com.jjkmod.server.ServerTechniques.RCT);
        d.vowsKnown.add("last_stand");
        d.vowsKnown.add("energy_sacrifice");
        double before = ServerProgression.SERVICE.maxEnergy(d, false);
        com.jjkmod.server.ServerVows.swearAs(p, "last_stand", survival);
        com.jjkmod.server.ServerVows.swearAs(p, "energy_sacrifice", survival);
        double after = ServerProgression.SERVICE.maxEnergy(d, false);
        h.assertTrue(Math.abs(after - before * 1.25) < 1e-6, "capacity " + before + " -> " + after);
        d.energy = after;
        var check = com.jjkmod.server.ServerTechniques.castAs(p, com.jjkmod.server.ServerTechniques.RCT, survival);
        h.assertTrue(check != com.jjkmod.core.technique.TechniqueService.CastCheck.OK, "RCT worked under Last Stand");
        // Creative: a separate test set that doesn't touch the earned vows.
        var creative = com.jjkmod.core.energy.CursedEnergy.Mode.CREATIVE;
        h.assertTrue(com.jjkmod.server.ServerVows.swearAs(p, "maximum_output", creative) == com.jjkmod.core.vow.VowRules.Result.OK, "Creative couldn't test a vow");
        h.assertTrue(d.creativeVows.contains("maximum_output") && !d.vows.contains("maximum_output"), "Creative vow leaked into earned vows");
        h.succeed();
    }
    // ------------------------------------------------------------------ voice lines (spec 19)

    /** Lines play only when recorded; unknown or unrecorded lines stay silent; a domain falls back to the generic call. */
    static void voiceLinesPlayOnlyWhenRecorded(GameTestHelper h) {
        ServerPlayer p = player(h);
        h.assertFalse(com.jjkmod.server.ServerVoice.play(p, "not_a_line"), "an unknown line played");
        int recorded = 0;
        for (String id : com.jjkmod.core.voice.VoiceLines.defaults().all().keySet()) {
            boolean installed = com.jjkmod.server.ServerVoice.installed(id);
            h.assertTrue(com.jjkmod.server.ServerVoice.play(p, id) == installed, id + ": played=" + !installed + " but installed=" + installed);
            if (installed) recorded++;
        }
        String line = com.jjkmod.core.voice.VoiceLines.domainLine("jjkmod:malevolent_shrine_vessel", com.jjkmod.server.ServerVoice::installed);
        h.assertTrue(line.equals(com.jjkmod.server.ServerVoice.installed("domain_malevolent_shrine") ? "domain_malevolent_shrine" : "domain_expansion"),
                "wrong domain line " + line);
        com.jjkmod.JjkMod.LOGGER.info("Voice lines recorded: {} of {}", recorded, com.jjkmod.core.voice.VoiceLines.defaults().all().size());
        h.succeed();
    }}
