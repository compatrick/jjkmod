package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Choose the preferred Special Grade for the weighted hard-pity roll (60% target / 40% other, proposed). */
public final class PityTargetScreen extends Screen {
    private final Screen parent;

    public PityTargetScreen(Screen parent) {
        super(Component.translatable("jjkmod.target.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<Innate> specials = InnateRoster.defaults().ofGrade(Grade.SPECIAL).stream().filter(Innate::spinnable).toList();
        String current = ClientProgression.data().pityTarget;
        int colW = 150;
        int x0 = width / 2 - colW - 2;
        int y0 = 44;
        for (int i = 0; i < specials.size(); i++) {
            Innate in = specials.get(i);
            boolean sel = in.id().equals(current);
            Component label = Component.literal((sel ? "▶ " : "") + in.name()).withColor(Grade.SPECIAL.color());
            addRenderableWidget(Button.builder(label, b -> choose(in.id()))
                    .bounds(x0 + (i % 2) * (colW + 4), y0 + (i / 2) * 22, colW, 20).build());
        }
        int by = y0 + ((specials.size() + 1) / 2) * 22 + 8;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.target.none"), b -> choose(null))
                .bounds(width / 2 - 152, by, 148, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 + 4, by, 148, 20).build());
    }

    private void choose(String id) {
        ClientProgression.requestTarget(id);
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("jjkmod.target.explain"), width / 2, 28, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
