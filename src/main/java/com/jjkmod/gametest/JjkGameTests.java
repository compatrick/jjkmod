package com.jjkmod.gametest;

import com.jjkmod.JjkMod;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.server.ServerProgression;
import com.jjkmod.server.ServerTechniques;
import com.jjkmod.server.TrainingManager;
import com.jjkmod.core.technique.TechniqueService;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * In-game integration tests, run headlessly by {@code gradlew runGameTestServer} (a dedicated server).
 * Only registered when GameTests are enabled, so they never affect normal play.
 */
@SuppressWarnings("removal") // makeMockServerPlayerInLevel: deprecated upstream with no replacement yet
public final class JjkGameTests {
    private JjkGameTests() {}

    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, JjkMod.MODID);

    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();
    /** Per-test time limits (default 40 ticks). */
    private static final Map<String, Integer> MAX_TICKS = new java.util.HashMap<>();

    static {
        TESTS.put("dedicated_server_safety", JjkGameTests::dedicatedServerSafety);
        TESTS.put("gesture_registry_loads", JjkGameTests::gestureRegistryLoads);
        TESTS.put("progression_save_roundtrip", JjkGameTests::progressionSaveRoundTrip);
        TESTS.put("survival_spins_save_and_pity", JjkGameTests::survivalSpinsSaveAndPity);
        TESTS.put("creative_spins_isolated", JjkGameTests::creativeSpinsIsolated);
        TESTS.put("leaving_creative_reverts_equip", JjkGameTests::leavingCreativeRevertsEquip);
        TESTS.put("technique_cast_survival_rules", JjkGameTests::techniqueCastSurvivalRules);
        TESTS.put("training_enter_safe_and_return", JjkGameTests::trainingEnterSafeAndReturn);
        TESTS.put("training_refused_during_combat", JjkGameTests::trainingRefusedDuringCombat);
        TESTS.put("barrier_fills_air_and_expires", JjkGameTests::barrierFillsAirAndExpires);
        TESTS.put("scrolls_registered", JjkGameTests::scrollsRegistered);
        MAX_TICKS.put("barrier_fills_air_and_expires", 360);
        TESTS.put("ability_projectile_hits", Phase4Tests::projectileHits);
        TESTS.put("ability_target_cost_cooldown", Phase4Tests::targetCostCooldown);
        TESTS.put("ability_area_spares_allies", Phase4Tests::areaSparesAllies);
        TESTS.put("summons_expire", Phase4Tests::summonsExpire);
        TESTS.put("fox_form_stats", Phase4Tests::foxFormStats);
        TESTS.put("major_form_blocks_totem", Phase4Tests::majorFormBlocksTotem);
        TESTS.put("restriction_switch", Phase4Tests::restrictionSwitch);
        TESTS.put("restriction_scroll_unlock", Phase4Tests::restrictionScrollUnlock);
        TESTS.put("vessel_acceptance", Phase5Tests::acceptance);
        TESTS.put("vessel_rejection_extraction", Phase5Tests::rejectionAndExtraction);
        TESTS.put("vessel_missed_countdown_kills", Phase5Tests::missedCountdownKills);
        TESTS.put("vessel_overload_forces_sukuna", Phase5Tests::overloadForcesSukuna);
        TESTS.put("finger_bearer_drops_finger", Phase5Tests::fingerBearerDropsFinger);
        TESTS.put("curse_kill_grants_capacity", Phase5Tests::curseKillGrantsCapacity);
        TESTS.put("creative_awaken_god_and_revoke", Phase4Tests::creativeAwakenGodAndRevoke);
        TESTS.put("copy_mimicry_costs_more", Phase4Tests::copyMimicry);
        TESTS.put("spear_cancels_infinity", Phase4Tests::spearCancelsInfinity);
        TESTS.put("innate_tutorial_completes", Phase4Tests::innateTutorialCompletes);
        TESTS.put("worldgen_data_loads", Phase5bcTests::worldgenDataLoads);
        TESTS.put("school_places_board_and_chests", Phase5bcTests::schoolPlacesBoardAndChests);
        TESTS.put("mission_accept_spawn_complete", Phase5bcTests::missionAcceptSpawnComplete);
        TESTS.put("mission_cancel_cleans_up", Phase5bcTests::missionCancelCleansUp);
        TESTS.put("disaster_curse_special_grade", Phase5bcTests::disasterCurseIsSpecialGrade);
        TESTS.put("toji_challenge_full_flow", Phase5bcTests::tojiChallengeFullFlow);
        TESTS.put("toji_abort_returns_spear", Phase5bcTests::tojiAbortReturnsSpearWithoutDeath);
        TESTS.put("mahoraga_rejection_then_fight", Phase5bcTests::mahoragaRejectionThenFight);
        TESTS.put("mahoraga_creative_never_hostile", Phase5bcTests::mahoragaCreativeNeverHostile);
        TESTS.put("purple200_cost_and_cooldown", Phase5bcTests::purple200CostAndCrater);
        TESTS.put("spinner_guarantee_command", Phase5bcTests::spinnerGuaranteeCommand);
        TESTS.put("domain_cost_cooldown_one_at_a_time", Phase6Tests::costCooldownAndOneAtATime);
        TESTS.put("domain_sure_hit_and_simple_domain", Phase6Tests::sureHitAndSimpleDomain);
        TESTS.put("domain_clash_higher_grade_wins", Phase6Tests::clashHigherGradeWins);
        TESTS.put("domain_tie_stability_fight", Phase6Tests::tieBecomesStabilityFight);
        TESTS.put("domain_divine_authority", Phase6Tests::divineAuthority);
        TESTS.put("domain_death_forfeits_clash", Phase6Tests::deathEndsDomainAndForfeitsClash);
        TESTS.put("domain_throne_divine_sword", Phase6Tests::throneSword);
        TESTS.put("god_legit_unlock_and_stats", Phase7Tests::legitUnlockAndStats);
        TESTS.put("god_fox_charm", Phase7Tests::foxCharm);
        TESTS.put("god_divine_ascension", Phase7Tests::divineAscension);
        TESTS.put("god_mortal_ascension_hardcore", Phase7Tests::mortalAscensionHardcore);
        TESTS.put("god_creative_ascension_no_credit", Phase7Tests::creativeAscensionGivesNoCredit);
        TESTS.put("god_full_form_hardcore_cooldown", Phase7Tests::fullGodHardcoreCooldown);
        TESTS.put("hardcore_dragon_win_unlock", h -> {
            try {
                Phase8Tests.dragonWinUnlocksHardcoreOnAccept(h);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        TESTS.put("hardcore_no_creative_escape", Phase8Tests::noCreativeEscapeInHardcore);
        TESTS.put("one_unlock_shares_hardcore_with_everyone", h -> {
            try {
                Phase8Tests.oneUnlockSharesHardcoreWithEveryone(h);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        TESTS.put("end_transformation_button", Phase7Tests::endTransformationButton);
        TESTS.put("god_creative_progress", Phase7Tests::creativeProgressAwakensCreativeGod);
        TESTS.put("fx_presets_scale_per_player", Phase9Tests::presetsScaleParticlesPerPlayer);
        TESTS.put("sound_events_registered", Phase9Tests::soundEventsRegistered);
        TESTS.put("form_mirrored_for_other_clients", Phase9Tests::formMirroredForOtherClients);
        TESTS.put("domain_set_piece_follows_the_domain", Phase9Tests::domainSetPieceFollowsTheDomain);
        // Phase 10: multiplayer and release.
        TESTS.put("request_flood_is_rate_limited", Phase10Tests::requestFloodIsRateLimited);
        TESTS.put("dead_players_cannot_act", Phase10Tests::deadPlayersCannotAct);
        TESTS.put("forged_requests_are_harmless", Phase10Tests::forgedRequestsAreHarmless);
        TESTS.put("oversized_packets_are_refused", Phase10Tests::oversizedPacketsAreRefused);
        TESTS.put("admin_commands_need_operator", Phase10Tests::adminCommandsNeedOperator);
        TESTS.put("fifty_block_blast_stays_within_tick_budget", Phase10Tests::fiftyBlockBlastStaysWithinTickBudget);
        MAX_TICKS.put("fifty_block_blast_stays_within_tick_budget", 600);
        TESTS.put("advancements_load_and_award", Phase10Tests::advancementsLoadAndAward);
        TESTS.put("state_advancements_follow_earned_progress", Phase10Tests::stateAdvancementsFollowEarnedProgress);
        TESTS.put("sign_advancement_needs_earned_technique", Phase10Tests::signAdvancementNeedsEarnedTechnique);
        TESTS.put("glass_cannon_costs_cannot_be_dodged", Phase10Tests::glassCannonCostsCannotBeDodged);
        TESTS.put("vow_effects_apply", Phase10Tests::vowEffectsApply);
        TESTS.put("voice_lines_play_only_when_recorded", Phase10Tests::voiceLinesPlayOnlyWhenRecorded);
        MAX_TICKS.put("domain_sure_hit_and_simple_domain", 80);
        MAX_TICKS.put("domain_clash_higher_grade_wins", 100);
        MAX_TICKS.put("domain_tie_stability_fight", 100);
        MAX_TICKS.put("domain_divine_authority", 100);
        MAX_TICKS.put("toji_challenge_full_flow", 420);
        MAX_TICKS.put("purple200_cost_and_cooldown", 980);
        MAX_TICKS.put("school_places_board_and_chests", 200);
        MAX_TICKS.put("ability_projectile_hits", 60);
        MAX_TICKS.put("summons_expire", 480);
        MAX_TICKS.put("innate_tutorial_completes", 120);
        TESTS.forEach((name, fn) -> FUNCTIONS.register(name, () -> fn));
    }


    public static void register(IEventBus modBus) {
        FUNCTIONS.register(modBus);
        modBus.addListener(JjkGameTests::onRegisterTests);
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> env = event.registerEnvironment(id("default"), new TestEnvironmentDefinition[0]);
        for (String name : TESTS.keySet()) {
            ResourceKey<Consumer<GameTestHelper>> fn = ResourceKey.create(Registries.TEST_FUNCTION, id(name));
            event.registerTest(id(name), new FunctionGameTestInstance(fn,
                    new TestData<>(env, id("empty"), MAX_TICKS.getOrDefault(name, 40), 0, true)));
        }
    }

    /** Spec section 1: "Dedicated servers must not load client-only VR classes." */
    private static void dedicatedServerSafety(GameTestHelper helper) {
        if (FMLEnvironment.getDist() == Dist.DEDICATED_SERVER) {
            helper.assertFalse(JjkMod.clientEntrypointLoaded, "Client entrypoint was loaded on a dedicated server");
            helper.assertFalse(JjkMod.clientVrClassesLoaded,
                    "Client VR input classes were loaded on a dedicated server");
        }
        helper.succeed();
    }

    /** The data-driven gesture registry must load and be conflict-free inside the real game environment too. */
    private static void gestureRegistryLoads(GameTestHelper helper) {
        GestureRegistry reg = GestureRegistry.loadDefault();
        helper.assertTrue(reg.size() > 0, "Gesture registry is empty");
        helper.assertTrue(reg.findConflicts().isEmpty(), "Gesture conflicts: " + reg.findConflicts());
        helper.succeed();
    }

    /** Phase 2 exit test "reopen without loss": the real attachment codec round-trips through NBT. */
    private static void progressionSaveRoundTrip(GameTestHelper helper) {
        ProgressionData d = new ProgressionData();
        Rng rng = Rng.seeded(99);
        for (int i = 0; i < 150; i++) ServerProgression.SERVICE.spin(d, false, rng);
        for (int i = 0; i < 20; i++) ServerProgression.SERVICE.spin(d, true, rng);
        ServerProgression.SERVICE.setTarget(d, "jjkmod:judgment");
        d.earnedCapacity = 125;
        d.energy = 321;

        Tag tag = ModAttachments.PROGRESSION_CODEC.codec().encodeStart(NbtOps.INSTANCE, d).getOrThrow();
        ProgressionData back = ModAttachments.PROGRESSION_CODEC.codec().parse(NbtOps.INSTANCE, tag).getOrThrow();
        helper.assertTrue(ProgressionJson.toJson(d).equals(ProgressionJson.toJson(back)),
                "Progression changed across save/load");
        helper.succeed();
    }

    /** Server-side spins on a real player: saved to the attachment, first innate equipped with full energy, pity holds. */
    private static void survivalSpinsSaveAndPity(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        Rng unlucky = () -> 0.999999;
        ProgressionService.SpinOutcome first = ServerProgression.spin(p, false, unlucky);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        helper.assertTrue(d.owned.contains(first.innate().id()), "spin not saved on the player");
        helper.assertTrue(first.innate().id().equals(d.equipped), "first innate not equipped");
        helper.assertTrue(d.energy > 0 && d.energy == ServerProgression.SERVICE.maxEnergy(d, false),
                "first innate should start with a full reserve");
        for (int i = 2; i < 100; i++) ServerProgression.spin(p, false, unlucky);
        ProgressionService.SpinOutcome hundredth = ServerProgression.spin(p, false, unlucky);
        helper.assertTrue(hundredth.innate().grade() == Grade.SPECIAL, "spin 100 must be Special Grade");
        helper.assertTrue(d.pity == 0 && d.spins == 100, "pity/spin count wrong: " + d.pity + "/" + d.spins);
        helper.succeed();
    }

    /** Phase 2 exit test "no creative contamination". */
    private static void creativeSpinsIsolated(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        Rng rng = Rng.seeded(5);
        for (int i = 0; i < 50; i++) ServerProgression.spin(p, true, rng);
        helper.assertTrue(d.owned.isEmpty(), "creative spins leaked into the legitimate collection");
        helper.assertTrue(d.equipped == null && d.pity == 0 && d.spins == 0, "creative spins changed legit state");
        helper.assertTrue(!d.creativeOwned.isEmpty() && d.creativeSpins == 50, "creative state not recorded");
        helper.succeed();
    }

    /** Leaving Creative (through the real game-mode change event) drops temporary test equips. */
    private static void leavingCreativeRevertsEquip(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.owned.add("jjkmod:cloning");
        d.equipped = "jjkmod:cloning";
        p.setGameMode(GameType.CREATIVE);
        ServerProgression.SERVICE.equip(d, "jjkmod:the_honored_one", true);
        helper.assertTrue("jjkmod:the_honored_one".equals(d.creativeEquipped), "creative equip failed");
        p.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(d.creativeEquipped == null, "creative equip survived leaving Creative");
        helper.assertTrue("jjkmod:cloning".equals(d.equipped), "legit equip changed");
        helper.succeed();
    }

    // ------------------------------------------------------------------ Phase 3

    /** Survival rules through the real server cast pipeline: learned, energy cost, cooldown, pending technique. */
    private static void techniqueCastSurvivalRules(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.owned.add("jjkmod:cloning");
        d.equipped = "jjkmod:cloning";
        d.energy = 1000;
        var survival = com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL;
        String rct = ServerTechniques.RCT;
        helper.assertTrue(ServerTechniques.castAs(p, rct, survival) == TechniqueService.CastCheck.NOT_LEARNED,
                "unlearned technique was castable in survival");
        d.learned.add(rct);
        helper.assertTrue(ServerTechniques.castAs(p, rct, survival) == TechniqueService.CastCheck.OK, "learned RCT not castable");
        helper.assertTrue(Math.abs(d.energy - 700) < 1e-6, "RCT should cost 300, energy now " + d.energy);
        helper.assertTrue(d.cooldowns.containsKey(rct), "cooldown not started");
        helper.assertTrue(ServerTechniques.castAs(p, rct, survival) == TechniqueService.CastCheck.COOLDOWN, "cooldown ignored");
        helper.assertTrue("jjkmod:cloning".equals(d.equipped), "casting changed the equipped innate");
        helper.assertTrue(ServerTechniques.castAs(p, "jjkmod:domain_amplification", survival)
                == TechniqueService.CastCheck.UNAVAILABLE, "pending technique was castable");
        helper.succeed();
    }

    /** Enter training: moved to the private dimension; nothing can be hurt there; leaving restores everything. */
    private static void trainingEnterSafeAndReturn(GameTestHelper helper) {
        // The GameTest world has no datapack dimensions, so the Nether stands in for jjkmod:training here.
        TrainingManager.useDimensionForTests(net.minecraft.world.level.Level.NETHER);
        try {
            trainingEnterSafeAndReturnBody(helper);
        } finally {
            TrainingManager.useDimensionForTests(null);
        }
    }

    private static void trainingEnterSafeAndReturnBody(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        net.minecraft.server.level.ServerLevel home = p.level();
        double hx = p.getX(), hz = p.getZ();
        p.setHealth(15f);
        var r = TrainingManager.startTechnique(p, ServerTechniques.RCT, true);
        helper.assertTrue(r == TrainingManager.StartResult.OK, "start failed: " + r);
        helper.assertTrue(p.level().dimension() == net.minecraft.world.level.Level.NETHER, "not moved to the training dimension");
        helper.assertTrue(TrainingManager.inSession(p), "no session");
        helper.assertTrue(!p.getData(ModAttachments.TRAINING_RETURN).isEmpty(), "return point not persisted");
        helper.assertTrue(p.getHealth() <= p.getMaxHealth() / 2f + 0.01f, "RCT drill should halve health");

        // Damage is impossible inside training (Hardcore safety), shown on a mob that is not invulnerable.
        net.minecraft.server.level.ServerLevel training = p.level();
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(training, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        zombie.snapTo(p.getX() + 3, p.getY(), p.getZ());
        training.addFreshEntity(zombie);
        float before = zombie.getHealth();
        zombie.hurtServer(training, training.damageSources().generic(), 5f);
        helper.assertTrue(zombie.getHealth() == before, "damage was dealt inside training");
        zombie.discard();

        TrainingManager.leave(p);
        helper.assertTrue(p.level() == home, "not returned to the original dimension");
        helper.assertTrue(Math.abs(p.getX() - hx) < 0.01 && Math.abs(p.getZ() - hz) < 0.01, "not returned to the original spot");
        helper.assertTrue(Math.abs(p.getHealth() - 15f) < 0.01f, "health not restored: " + p.getHealth());
        helper.assertTrue(p.getData(ModAttachments.TRAINING_RETURN).isEmpty(), "return point not cleared");
        helper.assertTrue(!TrainingManager.inSession(p), "session still active");
        helper.succeed();
    }

    /** Training can't be used to escape an active fight. */
    private static void trainingRefusedDuringCombat(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        ServerProgression.markCombat(p);
        var r = TrainingManager.startTechnique(p, ServerTechniques.RCT, true);
        helper.assertTrue(r == TrainingManager.StartResult.IN_COMBAT, "entered training during combat: " + r);
        helper.assertTrue(p.level().dimension() != TrainingManager.TRAINING, "player was moved anyway");
        helper.succeed();
    }

    /** Basic Barrier only fills air, and the wall removes itself after its duration (scheduled block ticks). */
    private static void barrierFillsAirAndExpires(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        // Stand inside this test's own area (the default position is spawn-protected for non-op players).
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(0.5, 0, 0.5));
        p.snapTo(at.x, at.y, at.z, 0f, 0f);
        ProgressionData d = p.getData(ModAttachments.PROGRESSION);
        d.learned.add(ServerTechniques.BARRIER);
        d.owned.add("jjkmod:limitless");
        d.equipped = "jjkmod:limitless";
        d.energy = 6000;
        var check = ServerTechniques.castAs(p, ServerTechniques.BARRIER, com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL);
        helper.assertTrue(check == TechniqueService.CastCheck.OK, "barrier cast failed: " + check);
        net.minecraft.core.BlockPos front = p.blockPosition().relative(p.getDirection(), 2);
        var veil = com.jjkmod.registry.ModContent.BARRIER_VEIL.get();
        helper.assertTrue(p.level().getBlockState(front).is(veil), "no barrier block in front of the player");
        int duration = (int) ServerTechniques.SERVICE.roster().get(ServerTechniques.BARRIER).orElseThrow()
                .durationTicks(com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL);
        helper.runAfterDelay(duration + 5, () -> {
            helper.assertTrue(!p.level().getBlockState(front).is(veil), "barrier did not expire");
            helper.succeed();
        });
    }

    /** One scroll per available technique, none for the pending one. */
    private static void scrollsRegistered(GameTestHelper helper) {
        var scrolls = com.jjkmod.registry.ModContent.SCROLLS;
        helper.assertTrue(scrolls.size() == 6, "expected 6 scrolls, got " + scrolls.size());
        helper.assertTrue(!scrolls.containsKey("jjkmod:domain_amplification"), "pending technique has a scroll");
        for (var e : scrolls.entrySet()) {
            helper.assertTrue(e.getValue().get().techniqueId().equals(e.getKey()), "scroll mapped to wrong technique");
        }
        helper.succeed();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(JjkMod.MODID, path);
    }
}
