package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Offered the first time an innate is equipped (spec 2.1): a tailored, safe tutorial of its abilities. */
public final class InnateTutorialOfferScreen extends Screen {
    private final String innateId;
    private final String innateName;

    public InnateTutorialOfferScreen(String innateId, String innateName) {
        super(Component.translatable("jjkmod.innate_tutorial.title", innateName));
        this.innateId = innateId;
        this.innateName = innateName;
    }

    @Override
    protected void init() {
        int cx = width / 2 - 100, y = height / 2;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.innate_tutorial.start"), b -> {
            ClientController.get().markInnateTutorialOffered(innateId);
            AbilitiesScreen.request("innate_tutorial", innateId);
            minecraft.setScreen(null);
        }).bounds(cx, y, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.innate_tutorial.skip"), b -> {
            ClientController.get().markInnateTutorialOffered(innateId);
            minecraft.setScreen(null);
        }).bounds(cx, y + 24, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.onboarding.later"), b -> onClose())
                .bounds(cx, y + 48, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 40, 0xFFFFD27F);
        g.drawCenteredString(font, Component.translatable("jjkmod.innate_tutorial.body", innateName), width / 2, height / 2 - 22, 0xFFCCCCCC);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
