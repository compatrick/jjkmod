package com.jjkmod;

import com.jjkmod.client.ClientController;
import com.jjkmod.client.ClientProgression;
import com.jjkmod.client.EnergyHud;
import com.jjkmod.client.JjkClientConfig;
import com.jjkmod.client.TutorialHud;
import com.jjkmod.client.TrainingHud;
import com.jjkmod.client.ClientTraining;
import com.jjkmod.client.screen.HandSignGuideScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Client-only entry point. Never loaded on a dedicated server. */
@Mod(value = JjkMod.MODID, dist = Dist.CLIENT)
public class JjkModClient {
    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(JjkMod.MODID, "main"));

    /** Desktop R; VR players bind it to controller Grip in Vivecraft's bindings. Spec section 2 fallback menu. */
    public static final KeyMapping MENU_KEY = new KeyMapping("key.jjkmod.menu", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, CATEGORY);
    /** Spec section 2 desktop proposal: B = innate selection (collection). */
    public static final KeyMapping COLLECTION_KEY = new KeyMapping("key.jjkmod.collection", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, CATEGORY);
    /** Spec section 2 desktop proposal: V = activate the selected technique. */
    public static final KeyMapping CAST_KEY = new KeyMapping("key.jjkmod.cast", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, CATEGORY);
    /** Hold to focus-recharge cursed energy (keyboard/controller equivalent of both palms up). */
    public static final KeyMapping FOCUS_KEY = new KeyMapping("key.jjkmod.focus", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z, CATEGORY);

    public JjkModClient(IEventBus modBus, ModContainer container) {
        JjkMod.clientEntrypointLoaded = true;
        container.registerConfig(ModConfig.Type.CLIENT, JjkClientConfig.SPEC);
        modBus.addListener(JjkModClient::registerKeys);
        modBus.addListener(JjkModClient::registerHud);
        modBus.addListener(ClientProgression::registerHandlers);
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            com.jjkmod.client.model.JjkMobModels.LAYERS.forEach((name, layer) ->
                    e.registerLayerDefinition(layer, com.jjkmod.client.model.JjkMobModels.DEFINITIONS.get(name)));
            e.registerLayerDefinition(com.jjkmod.client.model.GodRegaliaModel.ROBES, com.jjkmod.client.model.GodRegaliaModel::robes);
            e.registerLayerDefinition(com.jjkmod.client.model.GodRegaliaModel.GLOW, com.jjkmod.client.model.GodRegaliaModel::glow);
            e.registerLayerDefinition(com.jjkmod.client.model.FoxSpiritModel.LAYER, com.jjkmod.client.model.FoxSpiritModel::create);
            e.registerLayerDefinition(com.jjkmod.client.model.HeianArmsModel.WIDE, () -> com.jjkmod.client.model.HeianArmsModel.create(false));
            e.registerLayerDefinition(com.jjkmod.client.model.HeianArmsModel.SLIM, () -> com.jjkmod.client.model.HeianArmsModel.create(true));
            com.jjkmod.client.model.DomainPieceModels.LAYERS.forEach((kind, l) -> {
                e.registerLayerDefinition(l.solid(), () -> com.jjkmod.client.model.DomainPieceModels.build(kind)[0]);
                e.registerLayerDefinition(l.glow(), () -> com.jjkmod.client.model.DomainPieceModels.build(kind)[1]);
            });
        });
        // Full God regalia on players (both skin types), drawn when the player's synced form is "god".
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers e) -> {
            for (var skin : e.getSkins()) {
                net.minecraft.client.renderer.entity.player.AvatarRenderer<net.minecraft.client.player.AbstractClientPlayer> r = e.getPlayerRenderer(skin);
                if (r != null) {
                    r.addLayer(new com.jjkmod.client.GodRegaliaLayer(r, e.getEntityModels()));
                    r.addLayer(new com.jjkmod.client.SukunaMarkingsLayer(r, e.getEntityModels()));
                }
            }
        });
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
        {
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.CURSED_PROJECTILE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
            // Phase 9: original 3D models and skins per enemy.
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.CURSED_SPIRIT.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "cursed_spirit"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.FINGER_BEARER.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "finger_bearer"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.TOJI.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "toji"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.MAHORAGA.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "mahoraga"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.JOGO.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "jogo"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.DAGON.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "dagon"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.HANAMI.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "hanami"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.MAHITO.get(), ctx -> new com.jjkmod.client.JjkMobRenderer(ctx, "mahito"));
            e.registerEntityRenderer(com.jjkmod.registry.ModContent.DOMAIN_PIECE.get(), com.jjkmod.client.DomainPieceRenderer::new);
        });
        NeoForge.EVENT_BUS.addListener(JjkModClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(com.jjkmod.client.FoxFormRenderer::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onMovementInput);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onScreenInit);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onLoggingOut);
        // Phase 9: tell the server this player's graphics preset and comfort choice on joining.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> JjkClientConfig.sendFxPrefs());
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(MENU_KEY);
        event.register(COLLECTION_KEY);
        event.register(FOCUS_KEY);
        event.register(CAST_KEY);
    }

    private static void registerHud(RegisterGuiLayersEvent event) {
        // Directly above the hearts: registered after PLAYER_HEALTH and before ARMOR_LEVEL, so armor moves up.
        event.registerAbove(VanillaGuiLayers.PLAYER_HEALTH, Identifier.fromNamespaceAndPath(JjkMod.MODID, "cursed_energy"),
                EnergyHud::render);
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "tutorial"), TutorialHud::render);
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "training"), TrainingHud::render);
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "form"), com.jjkmod.client.FormHud::render);
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "challenge"), com.jjkmod.client.ChallengeHud::render);
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "hand_debug"), com.jjkmod.client.GestureDebug::render);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        ClientController.get().onClientTick(Minecraft.getInstance());
    }

    private static void onMovementInput(MovementInputUpdateEvent event) {
        ClientController.get().applyMovement(event.getInput());
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientProgression.clear();
        ClientTraining.clear();
        com.jjkmod.client.ClientForms.clear();
        EnergyHud.reset();
        com.jjkmod.client.ClientChallenge.clear();
    }

    /**
     * Someone unlocked Hardcore on the server we're playing on: everyone gets it (D-093), so this installation records
     * it for the local player and Hardcore appears when creating worlds here too.
     */
    public static void recordSharedHardcore(String by) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || hardcoreUnlocked()) return;
        var store = new com.jjkmod.core.hardcore.EligibilityStore(com.jjkmod.server.ServerHardcore.file());
        var id = mc.getUser().getProfileId();
        if (id != null && store.grant(id.toString(), mc.player.getGameProfile().name(), System.currentTimeMillis(), by == null ? "?" : by)) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("jjkmod.hardcore.shared_local", by), false);
        }
    }

    /** Hardcore eligibility of the local player (the same file the integrated server writes). */
    public static boolean hardcoreUnlocked() {
        var id = Minecraft.getInstance().getUser().getProfileId();
        var store = new com.jjkmod.core.hardcore.EligibilityStore(com.jjkmod.server.ServerHardcore.file());
        return (id != null && store.isEligible(id.toString())) || store.anyUnlocked(); // one unlocks it, all get it (D-093)
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        // Spec 2.1: the Hand Sign Guide is a permanent pause-menu entry.
        if (event.getScreen() instanceof PauseScreen pause) {
            event.addListener(Button.builder(Component.translatable("jjkmod.guide.title"),
                    b -> Minecraft.getInstance().setScreen(new HandSignGuideScreen(pause)))
                    .bounds(4, 4, 110, 20).build());
        }
        // Spec 16: Hardcore stays hidden until it is unlocked (eligibility lives outside any world). Choosing it on the
        // Create World screen before then quietly falls back to Survival.
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create && !hardcoreUnlocked()) {
            create.getUiState().addListener(s -> {
                if (s.getGameMode() == net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.HARDCORE) {
                    s.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.SURVIVAL);
                }
            });
        }
        // Spec 3: main-menu spinner. Spins are server-validated, so it picks a world and opens the spinner on join.
        if (event.getScreen() instanceof TitleScreen title) {
            event.addListener(Button.builder(Component.translatable("jjkmod.spinner.title_button"), b -> {
                ClientController.get().openSpinnerOnNextJoin();
                Minecraft.getInstance().setScreen(new SelectWorldScreen(title));
            }).bounds(4, 4, 110, 20).build());
        }
    }
}
