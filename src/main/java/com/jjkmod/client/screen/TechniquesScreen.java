package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.client.ClientProgression;
import com.jjkmod.client.ClientTraining;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Universal techniques (spec 12): cast without switching innates, choose the V-key technique, open the guide entry or
 * practise safely. VR controller players reach this from the Grip menu and point + Trigger.
 */
public final class TechniquesScreen extends Screen {
    private final Screen parent;

    public TechniquesScreen(Screen parent) {
        super(Component.translatable("jjkmod.techniques.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<Technique> list = TechniqueRoster.defaults().all();
        int y = 40;
        int x = width / 2 - 170;
        for (Technique t : list) {
            boolean usable = t.available() && (ClientProgression.creative() || ClientProgression.data().learned.contains(t.id()));
            Button cast = addRenderableWidget(Button.builder(Component.translatable("jjkmod.techniques.cast"), b -> {
                ClientController.get().castTechnique(t.id());
                onClose();
            }).bounds(x + 180, y, 50, 20).build());
            cast.active = usable;
            Button select = addRenderableWidget(Button.builder(selectLabel(t), b -> {
                ClientController.get().selectTechnique(t.id());
                rebuildWidgets();
            }).bounds(x + 232, y, 36, 20).build());
            select.active = usable;
            select.setTooltip(Tooltip.create(Component.translatable("jjkmod.techniques.select_tip")));
            Button practice = addRenderableWidget(Button.builder(Component.translatable("jjkmod.techniques.practice"), b -> {
                ClientTraining.requestPreview(t.id());
                onClose();
            }).bounds(x + 270, y, 70, 20).build());
            practice.active = t.available() && !ClientTraining.active();
            practice.setTooltip(Tooltip.create(Component.translatable("jjkmod.techniques.practice_tip")));
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.guide"),
                b -> minecraft.setScreen(new HandSignGuideScreen(this))).bounds(width / 2 - 102, y + 6, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 + 2, y + 6, 100, 20).build());
    }

    private static Component selectLabel(Technique t) {
        return Component.literal(t.id().equals(ClientController.get().selectedTechnique()) ? "[V]" : "V");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("jjkmod.techniques.subtitle"), width / 2, 24, 0xFFAAAAAA);
        long now = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        int y = 46;
        int x = width / 2 - 170;
        for (Technique t : TechniqueRoster.defaults().all()) {
            boolean learned = ClientProgression.data().learned.contains(t.id());
            int color = !t.available() ? 0xFF777777 : learned ? 0xFFFFFFFF : 0xFFBBBBBB;
            g.drawString(font, t.name(), x, y - 4, color);
            String status;
            if (!t.available()) status = Component.translatable("jjkmod.techniques.pending").getString();
            else if (learned) {
                Long ready = ClientProgression.data().cooldowns.get(t.id());
                long left = ready == null ? 0 : Math.max(0, ready - now);
                status = left > 0 ? Component.translatable("jjkmod.techniques.cooldown", (left + 19) / 20).getString()
                        : Component.translatable("jjkmod.techniques.ready", (int) t.costSurvival()).getString();
            } else if (ClientProgression.creative()) status = Component.translatable("jjkmod.techniques.creative").getString();
            else status = Component.translatable("jjkmod.techniques.locked").getString();
            g.drawString(font, status, x, y + 6, learned ? 0xFF9FD3FF : 0xFF888888);
            y += 24;
        }
        String learnedCount = String.format(Locale.ROOT, "%d/%d", ClientProgression.data().learned.size(),
                TechniqueRoster.defaults().godChecklist().size());
        g.drawString(font, Component.translatable("jjkmod.techniques.progress", learnedCount), 6, height - 14, 0xFF888888);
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
