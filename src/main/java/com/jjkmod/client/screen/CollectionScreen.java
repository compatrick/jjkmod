package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.innate.UnlockMethod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Collection and equip screen (spec section 3). One tab per grade keeps every tier on screen without scrolling.
 * Undiscovered innates are hidden silhouettes ("???"). In Creative everything can be equipped for testing only.
 */
public final class CollectionScreen extends Screen {
    private final Screen parent;
    private final InnateRoster roster = InnateRoster.defaults();
    private Grade tab = Grade.GRADE_4;
    private Innate selected;

    public CollectionScreen(Screen parent) {
        super(Component.translatable("jjkmod.collection.title"));
        this.parent = parent;
        ClientProgression.equipped().ifPresent(i -> {
            tab = i.grade();
            selected = i;
        });
    }

    @Override
    protected void init() {
        // Grade tabs.
        Grade[] grades = Grade.values();
        int tabW = Math.min(64, (width - 20) / grades.length - 2);
        int tx = width / 2 - (grades.length * (tabW + 2)) / 2;
        for (Grade gr : grades) {
            long owned = roster.ofGrade(gr).stream().filter(i -> ClientProgression.owns(i.id())).count();
            Component label = Component.literal(shortName(gr) + " " + owned + "/" + roster.ofGrade(gr).size()).withColor(gr.color());
            Button b = addRenderableWidget(Button.builder(label, btn -> {
                tab = gr;
                selected = null;
                rebuildWidgets();
            }).bounds(tx, 30, tabW, 20).build());
            b.setTooltip(Tooltip.create(Component.literal(gr.display())));
            b.active = gr != tab;
            tx += tabW + 2;
        }

        // Cards for the selected tier.
        List<Innate> list = roster.ofGrade(tab);
        int cols = list.size() > 6 ? 3 : 2;
        int cardW = 130;
        int startX = width / 2 - (cols * (cardW + 4)) / 2;
        int y0 = 58;
        for (int i = 0; i < list.size(); i++) {
            Innate in = list.get(i);
            boolean known = ClientProgression.owns(in.id()) || ClientProgression.creative();
            boolean equipped = ClientProgression.equipped().map(e -> e.id().equals(in.id())).orElse(false);
            Component label = known
                    ? Component.literal((equipped ? "★ " : "") + in.name()).withColor(in.grade().color())
                    : Component.literal("???").withColor(0xFF555555);
            Button card = addRenderableWidget(Button.builder(label, b -> {
                selected = in;
                rebuildWidgets();
            }).bounds(startX + (i % cols) * (cardW + 4), y0 + (i / cols) * 22, cardW, 20).build());
            if (!known) card.setTooltip(Tooltip.create(lockedHint(in)));
        }

        int by = height - 28;
        Button equip = addRenderableWidget(Button.builder(Component.translatable("jjkmod.collection.equip"), b -> {
            if (selected != null) ClientProgression.requestEquip(selected.id());
        }).bounds(width / 2 - 154, by, 100, 20).build());
        equip.active = selected != null && canEquip(selected);
        // Creative unlock buttons for God of Jujutsu and Fox Spirit (creator request; test-only, never progression).
        if (ClientProgression.creative() && selected != null
                && com.jjkmod.core.spin.ProgressionService.CREATIVE_AWAKENABLE.contains(selected.id())) {
            Button awaken = addRenderableWidget(Button.builder(Component.translatable("jjkmod.collection.awaken", selected.name()),
                    b -> {
                        AbilitiesScreen.request("awaken", selected.id());
                        if (!selected.id().equals(com.jjkmod.core.ability.AbilityService.GOD)) onClose();
                    }).bounds(width / 2 - 154, by - 24, 308, 20).build());
            awaken.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("jjkmod.collection.awaken_tip")));
        }
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.collection.spinner"),
                b -> minecraft.setScreen(new SpinnerScreen(this))).bounds(width / 2 - 50, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 + 54, by, 100, 20).build());
    }

    private boolean canEquip(Innate i) {
        // God of Jujutsu must be awakened first (Awaken button); everything else is testable in Creative.
        if (ClientProgression.creative()) return i.grade() != Grade.DIVINE || ClientProgression.owns(i.id());
        return ClientProgression.data().owned.contains(i.id());
    }

    private static Component lockedHint(Innate i) {
        return Component.translatable(switch (i.unlock()) {
            case SPIN -> "jjkmod.collection.locked_spin";
            case CHALLENGE -> "jjkmod.collection.locked_challenge";
            case TBD -> "jjkmod.collection.locked_tbd";
            case COMPLETION -> "jjkmod.collection.locked_completion";
        });
    }

    private static String shortName(Grade g) {
        return switch (g) {
            case GRADE_4 -> "G4";
            case GRADE_3 -> "G3";
            case GRADE_2 -> "G2";
            case GRADE_1 -> "G1";
            case SPECIAL -> "SP";
            case CALAMITY -> "CA";
            case SIGNATURE -> "SG";
            case DIVINE -> "DV";
        };
    }

    @Override
    public void tick() {
        // Re-layout when the server confirms an equip (the star moves).
        String eq = ClientProgression.equipped().map(Innate::id).orElse(null);
        if (!java.util.Objects.equals(eq, lastEquipped)) {
            lastEquipped = eq;
            rebuildWidgets();
        }
    }

    private String lastEquipped = ClientProgression.equipped().map(Innate::id).orElse(null);

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
        long total = roster.all().stream().filter(i -> ClientProgression.data().owned.contains(i.id())).count();
        g.drawCenteredString(font, Component.translatable("jjkmod.collection.progress", total, roster.size()),
                width / 2, 20, 0xFFAAAAAA);
        if (ClientProgression.creative()) {
            g.drawString(font, Component.translatable("jjkmod.collection.creative_note"), 6, height - 44, 0xFFFFAA55);
        }

        if (selected != null) {
            boolean known = ClientProgression.owns(selected.id()) || ClientProgression.creative();
            int y = height - 82;
            int x = width / 2 - 154;
            if (known) {
                g.drawString(font, Component.literal(selected.name()).withColor(selected.grade().color()), x, y, 0xFFFFFFFF);
                g.drawString(font, selected.grade().display(), x, y + 11, selected.grade().color());
                int yy = y + 22;
                for (FormattedCharSequence line : font.split(FormattedText.of(selected.summary()), 308)) {
                    g.drawString(font, line, x, yy, 0xFFDDDDDD);
                    yy += 10;
                }
                if (selected.unlock() != UnlockMethod.SPIN && !ClientProgression.data().owned.contains(selected.id())) {
                    g.drawString(font, lockedHint(selected), x, yy, 0xFF888888);
                }
            } else {
                g.drawString(font, Component.literal("???"), x, y, 0xFF777777);
                g.drawString(font, lockedHint(selected), x, y + 11, 0xFF888888);
            }
        }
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
