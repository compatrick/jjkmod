package com.jjkmod.gametest;

import com.jjkmod.JjkMod;
import com.jjkmod.core.gesture.GestureRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Consumer;

/**
 * In-game integration tests, run headlessly by {@code gradlew runGameTestServer} (a dedicated server).
 * Only registered when GameTests are enabled, so they never affect normal play.
 */
public final class JjkGameTests {
    private JjkGameTests() {}

    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, JjkMod.MODID);

    static {
        FUNCTIONS.register("dedicated_server_safety", () -> JjkGameTests::dedicatedServerSafety);
        FUNCTIONS.register("gesture_registry_loads", () -> JjkGameTests::gestureRegistryLoads);
    }

    public static void register(IEventBus modBus) {
        FUNCTIONS.register(modBus);
        modBus.addListener(JjkGameTests::onRegisterTests);
    }

    private static void onRegisterTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> env = event.registerEnvironment(id("default"), new TestEnvironmentDefinition[0]);
        for (String name : new String[]{"dedicated_server_safety", "gesture_registry_loads"}) {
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

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(JjkMod.MODID, path);
    }
}
