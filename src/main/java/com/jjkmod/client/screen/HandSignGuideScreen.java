package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.core.gesture.GestureDefinition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Early Hand Sign Guide (spec section 2.1), reachable from the pause menu and the Jujutsu menu. Entries come from the
 * same gesture registry gameplay uses, so they cannot drift out of sync.
 *
 * <p>Phase 1 scope: searchable list with hand-sign, hold-time, controller and keyboard instructions. Animated 3D hand
 * demonstrations, live finger feedback and practice mode are Phase 3 deliverables.
 */
public final class HandSignGuideScreen extends Screen {
    private final Screen parent;
    private EditBox search;
    private int selected = 0;
    private List<GestureDefinition> filtered = new ArrayList<>();

    public HandSignGuideScreen(Screen parent) {
        super(Component.translatable("jjkmod.guide.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        search = new EditBox(font, 10, 30, 140, 18, Component.translatable("jjkmod.guide.search"));
        search.setHint(Component.translatable("jjkmod.guide.search"));
        search.setResponder(s -> refilter());
        refilter(); // adds the search box, entry buttons and Back
    }

    private void refilter() {
        String q = search == null ? "" : search.getValue().toLowerCase(Locale.ROOT).trim();
        filtered = new ArrayList<>();
        for (GestureDefinition g : ClientController.get().registry().all()) {
            if (q.isEmpty() || g.name().toLowerCase(Locale.ROOT).contains(q) || g.category().contains(q)) filtered.add(g);
        }
        selected = Math.min(selected, Math.max(0, filtered.size() - 1));
        // Rebuild entry buttons.
        clearWidgets();
        addRenderableWidget(search);
        int y = 54;
        for (int i = 0; i < filtered.size() && y < height - 40; i++, y += 22) {
            int idx = i;
            addRenderableWidget(Button.builder(Component.literal(filtered.get(i).name()), b -> selected = idx)
                    .bounds(10, y, 140, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(10, height - 30, 140, 20).build());
        setInitialFocus(search);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title, 10, 12, 0xFFFFFFFF);
        if (filtered.isEmpty()) {
            g.drawString(font, Component.translatable("jjkmod.guide.no_results"), 165, 30, 0xFFAAAAAA);
            return;
        }
        GestureDefinition d = filtered.get(selected);
        int x = 165;
        int w = width - x - 10;
        int y = 30;
        g.drawString(font, d.name(), x, y, 0xFFFFD27F);
        y += 14;
        g.drawString(font, Component.translatable("jjkmod.guide.hold", String.format(Locale.ROOT, "%.2f", d.holdSeconds()),
                Component.translatable("jjkmod.guide.unlocked")), x, y, 0xFFAAAAAA);
        y += 16;
        y = section(g, "jjkmod.guide.hand_sign", d.instructions(), x, y, w);
        y = section(g, "jjkmod.guide.controller", d.controllerInstructions(), x, y, w);
        y = section(g, "jjkmod.guide.desktop", d.desktopInstructions(), x, y, w);
        g.drawString(font, Component.translatable("jjkmod.guide.phase3_note"), x, Math.max(y, height - 24), 0xFF777777);
    }

    private int section(GuiGraphics g, String headerKey, String body, int x, int y, int w) {
        g.drawString(font, Component.translatable(headerKey), x, y, 0xFF9FD3FF);
        y += 11;
        for (FormattedCharSequence line : font.split(FormattedText.of(body), w)) {
            g.drawString(font, line, x, y, 0xFFFFFFFF);
            y += 10;
        }
        return y + 6;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
