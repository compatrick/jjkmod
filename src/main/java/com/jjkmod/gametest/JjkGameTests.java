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

    static {
        TESTS.put("dedicated_server_safety", JjkGameTests::dedicatedServerSafety);
        TESTS.put("gesture_registry_loads", JjkGameTests::gestureRegistryLoads);
        TESTS.put("progression_save_roundtrip", JjkGameTests::progressionSaveRoundTrip);
        TESTS.put("survival_spins_save_and_pity", JjkGameTests::survivalSpinsSaveAndPity);
        TESTS.put("creative_spins_isolated", JjkGameTests::creativeSpinsIsolated);
        TESTS.put("leaving_creative_reverts_equip", JjkGameTests::leavingCreativeRevertsEquip);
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
                    new TestData<>(env, id("empty"), 40, 0, true)));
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

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(JjkMod.MODID, path);
    }
}
