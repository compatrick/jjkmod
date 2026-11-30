package com.jjkmod;

import com.jjkmod.client.ClientController;
import com.jjkmod.client.TutorialHud;
import com.jjkmod.client.screen.HandSignGuideScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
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

    public JjkModClient(IEventBus modBus, ModContainer container) {
        JjkMod.clientEntrypointLoaded = true;
        modBus.addListener(JjkModClient::registerKeys);
        modBus.addListener(JjkModClient::registerHud);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onMovementInput);
        NeoForge.EVENT_BUS.addListener(JjkModClient::onScreenInit);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(MENU_KEY);
    }

    private static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(JjkMod.MODID, "tutorial"), TutorialHud::render);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        ClientController.get().onClientTick(Minecraft.getInstance());
    }

    private static void onMovementInput(MovementInputUpdateEvent event) {
        ClientController.get().applyMovement(event.getInput());
    }

    /** Spec 2.1: the Hand Sign Guide is a permanent pause-menu entry. */
    private static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof PauseScreen pause) {
            event.addListener(Button.builder(Component.translatable("jjkmod.guide.title"),
                    b -> Minecraft.getInstance().setScreen(new HandSignGuideScreen(pause)))
                    .bounds(4, 4, 110, 20).build());
        }
    }
}
