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
}
