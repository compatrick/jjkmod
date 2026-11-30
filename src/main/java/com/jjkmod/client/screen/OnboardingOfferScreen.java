package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** First-world onboarding offer (spec section 2.1): start, skip, or be asked again next time. */
public final class OnboardingOfferScreen extends Screen {
    public OnboardingOfferScreen() {
        super(Component.translatable("jjkmod.onboarding.title"));
    }

    @Override
    protected void init() {
        int cx = width / 2 - 100;
        int y = height / 2;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.onboarding.start"),
                b -> ClientController.get().startOnboarding(minecraft)).bounds(cx, y, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.onboarding.skip"), b -> {
            ClientController.get().skipOnboarding(minecraft);
            minecraft.setScreen(null);
        }).bounds(cx, y + 24, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.onboarding.later"), b -> onClose())
                .bounds(cx, y + 48, 200, 20).build());
    }

    @Override
    public void onClose() {
        ClientController.get().postponeOnboarding();
        super.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 50, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("jjkmod.onboarding.body"), width / 2, height / 2 - 30, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable("jjkmod.onboarding.replay_hint"), width / 2, height / 2 - 18, 0xFFAAAAAA);
    }
}
