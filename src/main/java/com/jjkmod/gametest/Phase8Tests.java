package com.jjkmod.gametest;

import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.hardcore.HardcoreRules;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.server.ServerHardcore;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Phase 8 GameTests: the Dragon verdict, accepting the unlock, eligibility outside worlds, no Creative in Hardcore. */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
final class Phase8Tests {
    private Phase8Tests() {}

    static void dragonWinUnlocksHardcoreOnAccept(GameTestHelper h) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("jjkmod-hardcore").resolve("eligibility.json");
        ServerHardcore.useStoreForTests(tmp);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        // Not God yet: the "we shall wait" ending, no offer.
        d.owned.add("jjkmod:limitless");
        h.assertTrue(ServerHardcore.onDragonDefeatedAs(p, true, false) == HardcoreRules.Verdict.NOT_GOD, "verdict");
        h.assertTrue(!d.hardcoreOffer && !ServerHardcore.accept(p), "an offer without qualifying");
        // Legitimate God, equipped, Survival: qualifies; accepting records eligibility outside the world.
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        h.assertTrue(ServerHardcore.onDragonDefeatedAs(p, true, false) == HardcoreRules.Verdict.QUALIFIED, "should qualify");
        h.assertTrue(d.hardcoreOffer, "no offer recorded");
        h.assertTrue(!ServerHardcore.eligible(p), "eligible before accepting");
        h.assertTrue(ServerHardcore.accept(p), "accept failed");
        h.assertTrue(ServerHardcore.eligible(p) && !d.hardcoreOffer, "not eligible after accepting");
        h.assertTrue(new com.jjkmod.core.hardcore.EligibilityStore(tmp).isEligible(p.getUUID().toString()), "not saved to the file");
        h.assertTrue(ServerHardcore.onDragonDefeatedAs(p, true, false) == HardcoreRules.Verdict.ALREADY, "re-offered");
        h.succeed();
    }

    static void noCreativeEscapeInHardcore(GameTestHelper h) {
        h.assertTrue(ServerHardcore.blocksSwitch(true, GameType.CREATIVE), "Creative must be blocked in Hardcore");
        h.assertTrue(!ServerHardcore.blocksSwitch(true, GameType.SPECTATOR), "spectator after death stays allowed");
        h.assertTrue(!ServerHardcore.blocksSwitch(false, GameType.CREATIVE), "normal worlds are unaffected");
        h.succeed();
    }

    /** "One unlocks it and all get it" (D-093): another player on the server is eligible once anyone accepts. */
    static void oneUnlockSharesHardcoreWithEveryone(GameTestHelper h) throws Exception {
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("jjkmod-hardcore").resolve("eligibility.json");
        ServerHardcore.useStoreForTests(tmp);
        ServerPlayer alice = h.makeMockServerPlayerInLevel();
        ServerPlayer bob = h.makeMockServerPlayerInLevel();
        h.assertTrue(!alice.getUUID().equals(bob.getUUID()), "mock players share a UUID");
        h.assertTrue(!ServerHardcore.eligible(bob), "eligible before anyone unlocked it");
        ProgressionData d = alice.getData(ModAttachments.PROGRESSION);
        d.owned.add(GodRules.GOD);
        d.equipped = GodRules.GOD;
        h.assertTrue(ServerHardcore.onDragonDefeatedAs(alice, true, false) == HardcoreRules.Verdict.QUALIFIED, "Alice should qualify");
        h.assertTrue(ServerHardcore.accept(alice), "accept failed");
        h.assertTrue(ServerHardcore.eligible(bob), "Bob didn't get Hardcore when Alice unlocked it");
        h.assertTrue(!bob.getData(ModAttachments.PROGRESSION).hardcoreOffer, "Bob needs no offer of his own");
        h.succeed();
    }}
