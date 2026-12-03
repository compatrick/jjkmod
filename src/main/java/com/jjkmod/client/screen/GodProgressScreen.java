package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.technique.TechniqueRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * God of Jujutsu progress (spec 9: "Show progress for innates, universal skills, fingers"). Legitimate progress only;
 * the unlock itself is granted by the server the moment the last requirement is met.
 */
public final class GodProgressScreen extends Screen {
    private final Screen parent;

    public GodProgressScreen(Screen parent) {
        super(Component.translatable("jjkmod.god.progress_title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 - 50, height - 30, 100, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        var d = ClientProgression.data();
        int y = 20;
        g.drawCenteredString(font, title, width / 2, y, 0xFFFFD86B);
        y += 16;
        boolean creative = ClientProgression.creative();
        if (creative) {
            g.drawCenteredString(font, Component.translatable("jjkmod.god.progress_creative"), width / 2, y, 0xFFFFB070);
            y += 12;
        }
        if (d.owned.contains(GodRules.GOD) || (creative && d.creativeOwned.contains(GodRules.GOD))) {
            g.drawCenteredString(font, Component.translatable("jjkmod.god.progress_done"), width / 2, y, 0xFFFFE6A0);
            if (d.ascension != null) {
                g.drawCenteredString(font, Component.translatable("jjkmod.god.ascended_" + d.ascension), width / 2, y + 12, 0xFFE0C0FF);
            }
            return;
        }
        GodRules.Progress pr = GodRules.progress(d, InnateRoster.defaults(), TechniqueRoster.defaults(), creative);
        y = bar(g, y, Component.translatable("jjkmod.god.innates", pr.innatesOwned(), pr.innatesTotal()), pr.innatesOwned(), pr.innatesTotal());
        y = list(g, y, pr.missingInnates());
        y = bar(g, y, Component.translatable("jjkmod.god.techniques", pr.techniquesLearned(), pr.techniquesTotal()), pr.techniquesLearned(), pr.techniquesTotal());
        y = list(g, y, pr.missingTechniques());
        y = bar(g, y, Component.translatable("jjkmod.god.fingers", pr.fingers(), GodRules.FINGERS), pr.fingers(), GodRules.FINGERS);
        g.drawCenteredString(font, Component.translatable("jjkmod.god.progress_note"), width / 2, Math.min(y + 6, height - 46), 0xFF888888);
    }

    private int bar(GuiGraphics g, int y, Component label, int have, int need) {
        int w = 220, x = width / 2 - w / 2;
        g.drawString(font, label, x, y, have >= need ? 0xFF9FFF9F : 0xFFFFFFFF);
        y += 10;
        g.fill(x, y, x + w, y + 5, 0xFF303030);
        g.fill(x, y, x + (int) (w * Math.min(1.0, have / (double) Math.max(1, need))), y + 5, have >= need ? 0xFF50D050 : 0xFFD8B040);
        return y + 9;
    }

    private int list(GuiGraphics g, int y, java.util.List<String> missing) {
        if (missing.isEmpty()) return y;
        String text = Component.translatable("jjkmod.god.missing").getString() + " " + String.join(", ", missing);
        for (FormattedCharSequence line : font.split(Component.literal(text), 300)) {
            g.drawString(font, line, width / 2 - 150, y, 0xFFAAAAAA);
            y += 9;
            if (y > height - 70) break;
        }
        return y + 4;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
