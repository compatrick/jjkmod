package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.client.ClientProgression;
import com.jjkmod.client.ClientTraining;
import com.jjkmod.core.gesture.GestureDefinition;
import com.jjkmod.core.gesture.HandConstraint;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandRole;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.input.InputMode;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Permanent Hand Sign Guide (spec 2.1): every movement gesture, emergency action and universal technique, generated
 * from the same gesture registry used in gameplay. Each entry shows an animated hand demonstration (front and side),
 * precise finger requirements, hold time, live feedback when finger tracking is available, controller and keyboard
 * equivalents, requirements and unlock status, and a Practice button (safe training ground, unlimited energy,
 * grants nothing).
 */
public final class HandSignGuideScreen extends Screen {
    /** A guide entry: a registered gesture, or a technique still awaiting its rules (no gesture yet). */
    private record Entry(String name, String category, GestureDefinition gesture, Technique technique) {}

    private final Screen parent;
    private EditBox search;
    private int selected = 0;
    private int listScroll = 0;
    private List<Entry> filtered = new ArrayList<>();
    private Button practiceButton;

    public HandSignGuideScreen(Screen parent) {
        super(Component.translatable("jjkmod.guide.title"));
        this.parent = parent;
        ClientController.get().onGuideOpened();
    }

    private static List<Entry> allEntries() {
        List<Entry> out = new ArrayList<>();
        TechniqueRoster techs = TechniqueRoster.defaults();
        for (GestureDefinition g : ClientController.get().registry().all()) {
            out.add(new Entry(g.name(), g.category(), g, techs.byGesture(g.id()).orElse(null)));
        }
        for (Technique t : techs.all()) {
            if (!t.available()) out.add(new Entry(t.name(), "technique", null, t));
        }
        List<String> order = List.of("technique", "movement", "energy", "system", "trait");
        out.sort(Comparator.comparingInt((Entry e) -> order.indexOf(e.category()) < 0 ? 99 : order.indexOf(e.category()))
                .thenComparing(Entry::category).thenComparing(Entry::name));
        return out;
    }

    @Override
    protected void init() {
        search = new EditBox(font, 8, 26, 130, 16, Component.translatable("jjkmod.guide.search"));
        search.setHint(Component.translatable("jjkmod.guide.search"));
        search.setResponder(s -> {
            listScroll = 0;
            refilter();
        });
        refilter();
    }

    private int visibleRows() {
        return Math.max(1, (height - 46 - 30) / 20);
    }

    private void refilter() {
        String q = search == null ? "" : search.getValue().toLowerCase(Locale.ROOT).trim();
        String prevName = filtered.isEmpty() ? null : filtered.get(Math.min(selected, filtered.size() - 1)).name();
        filtered = allEntries().stream()
                .filter(e -> q.isEmpty() || e.name().toLowerCase(Locale.ROOT).contains(q) || e.category().contains(q)
                        || (e.category().startsWith("innate:") && com.jjkmod.core.innate.InnateRoster.defaults()
                        .get(e.category().substring(7)).map(i -> i.name().toLowerCase(Locale.ROOT).contains(q)).orElse(false)))
                .toList();
        selected = 0;
        for (int i = 0; i < filtered.size(); i++) if (filtered.get(i).name().equals(prevName)) selected = i;

        clearWidgets();
        addRenderableWidget(search);
        int rows = visibleRows();
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, filtered.size() - rows)));
        int y = 46;
        for (int i = listScroll; i < filtered.size() && i < listScroll + rows; i++, y += 20) {
            int idx = i;
            Entry e = filtered.get(i);
            Component label = Component.literal((idx == selected ? "▶ " : "") + e.name());
            addRenderableWidget(Button.builder(label, b -> select(idx)).bounds(8, y, 130, 18).build());
        }
        if (filtered.size() > rows) {
            addRenderableWidget(Button.builder(Component.literal("▲"), b -> { listScroll = Math.max(0, listScroll - rows); refilter(); })
                    .bounds(140, 46, 14, 18).build());
            addRenderableWidget(Button.builder(Component.literal("▼"), b -> { listScroll += rows; refilter(); })
                    .bounds(140, 46 + 20, 14, 18).build());
        }
        practiceButton = addRenderableWidget(Button.builder(Component.translatable("jjkmod.guide.practice"), b -> practice())
                .bounds(width - 110, height - 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(8, height - 26, 130, 20).build());
        updatePractice();
        setInitialFocus(search);
    }

    private void select(int idx) {
        selected = idx;
        Entry e = filtered.get(idx);
        if (e.technique() != null) ClientController.get().onGuideEntryViewed(e.technique().id());
        refilter();
    }

    private Optional<Entry> current() {
        return filtered.isEmpty() ? Optional.empty() : Optional.of(filtered.get(Math.min(selected, filtered.size() - 1)));
    }

    private void updatePractice() {
        Entry e = current().orElse(null);
        practiceButton.visible = e != null && e.technique() != null;
        practiceButton.active = e != null && e.technique() != null && e.technique().available() && !ClientTraining.active();
    }

    private void practice() {
        current().filter(e -> e.technique() != null).ifPresent(e -> {
            ClientTraining.requestPreview(e.technique().id());
            minecraft.setScreen(null);
        });
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title, 8, 10, 0xFFFFFFFF);
        Entry e = current().orElse(null);
        if (e == null) {
            g.drawString(font, Component.translatable("jjkmod.guide.no_results"), 165, 30, 0xFFAAAAAA);
            return;
        }
        int x = 165;
        int w = width - x - 10;
        int y = 10;
        g.drawString(font, e.name(), x, y, 0xFFFFD27F);
        y += 12;
        g.drawString(font, statusLine(e), x, y, 0xFFAAAAAA);
        y += 12;

        float time = (minecraft.player == null ? 0 : minecraft.player.tickCount) + partialTick;
        GestureDefinition gd = e.gesture();
        if (gd != null) {
            Map<HandRole, Map<Finger, Boolean>> live = liveFingers(gd);
            int dx = x;
            HandSide dom = ClientController.get().profile().dominantHand;
            if (gd.either() != null) {
                HandDiagram.draw(g, font, gd.either(), dx, y, time, false, live.get(HandRole.MAIN), label("either"));
            } else {
                if (gd.main() != null) {
                    HandDiagram.draw(g, font, gd.main(), dx, y, time, dom == HandSide.LEFT, live.get(HandRole.MAIN), label("main"));
                    dx += HandDiagram.WIDTH + 6;
                }
                if (gd.off() != null) {
                    HandDiagram.draw(g, font, gd.off(), dx, y, time, dom != HandSide.LEFT, live.get(HandRole.OFF), label("off"));
                }
            }
            y += HandDiagram.HEIGHT + 6;

            y = section(g, "jjkmod.guide.hand_sign", gd.instructions(), x, y, w);
            y = requirements(g, gd, x, y, w);
            y = liveFeedback(g, gd, x, y, w);
            y = section(g, "jjkmod.guide.controller", gd.controllerInstructions(), x, y, w);
            section(g, "jjkmod.guide.desktop", gd.desktopInstructions(), x, y, w);
        } else if (e.technique() != null) {
            y = section(g, "jjkmod.guide.about", e.technique().description(), x, y + 4, w);
            g.drawString(font, Component.translatable("jjkmod.guide.pending_rules"), x, y, 0xFFFFAA55);
        }
    }

    private static String label(String role) {
        return Component.translatable("jjkmod.guide.hand." + role).getString();
    }

    private Component statusLine(Entry e) {
        String hold = e.gesture() == null ? "-" : String.format(Locale.ROOT, "%.2f", e.gesture().holdSeconds());
        Technique t = e.technique();
        if (t == null && e.category().startsWith("innate:")) {
            String innate = e.category().substring("innate:".length());
            String innateName = com.jjkmod.core.innate.InnateRoster.defaults().get(innate).map(i -> i.name()).orElse(innate);
            boolean owned = ClientProgression.owns(innate) || ClientProgression.creative();
            return Component.translatable("jjkmod.guide.ability_status", hold, innateName,
                    Component.translatable(owned ? "jjkmod.guide.status_owned" : "jjkmod.guide.status_innate_locked"));
        }
        if (t == null) return Component.translatable("jjkmod.guide.hold", hold, Component.translatable("jjkmod.guide.unlocked"));
        Component status;
        if (!t.available()) status = Component.translatable("jjkmod.guide.status_pending");
        else if (ClientProgression.data().learned.contains(t.id())) status = Component.translatable("jjkmod.guide.status_learned");
        else if (ClientProgression.creative()) status = Component.translatable("jjkmod.guide.status_creative");
        else status = Component.translatable("jjkmod.guide.status_locked", t.name());
        return Component.translatable("jjkmod.guide.technique_status", hold, status, (int) t.costSurvival(),
                (int) t.cooldownSurvival());
    }

    private int requirements(GuiGraphics g, GestureDefinition gd, int x, int y, int w) {
        List<String> lines = new ArrayList<>();
        addReqs(lines, gd.main(), "main");
        addReqs(lines, gd.off(), "off");
        addReqs(lines, gd.either(), "either");
        if (!Double.isNaN(gd.maxHandDistance())) lines.add(String.format(Locale.ROOT, "Hands within %.0f cm", gd.maxHandDistance() * 100));
        if (!Double.isNaN(gd.minHandDistance())) lines.add(String.format(Locale.ROOT, "Hands at least %.0f cm apart", gd.minHandDistance() * 100));
        return section(g, "jjkmod.guide.precise", String.join("; ", lines), x, y, w);
    }

    private static void addReqs(List<String> out, HandConstraint c, String role) {
        if (c == null) return;
        out.add(label(role) + ": " + String.join(", ", c.describe()));
    }

    /** Live per-requirement feedback from the current tracking frame, or why it isn't available. */
    private int liveFeedback(GuiGraphics g, GestureDefinition gd, int x, int y, int w) {
        ClientController c = ClientController.get();
        g.drawString(font, Component.translatable("jjkmod.guide.live"), x, y, 0xFF9FD3FF);
        y += 11;
        InputFrame f = c.lastFrame();
        if (c.mode() != InputMode.HAND_TRACKING || f == null) {
            for (FormattedCharSequence line : font.split(Component.translatable("jjkmod.guide.live_unavailable"), w)) {
                g.drawString(font, line, x, y, 0xFF888888);
                y += 10;
            }
            return y + 6;
        }
        HandSide dom = c.profile().dominantHand;
        List<HandConstraint.Check> checks = new ArrayList<>();
        if (gd.main() != null) checks.addAll(gd.main().explain(c.profile().normalize(dom, f.hand(dom)), f.headPosition(), f.headYaw(), c.profile()));
        if (gd.off() != null) checks.addAll(gd.off().explain(c.profile().normalize(dom.opposite(), f.hand(dom.opposite())), f.headPosition(), f.headYaw(), c.profile()));
        if (gd.either() != null) checks.addAll(gd.either().explain(c.profile().normalize(dom, f.hand(dom)), f.headPosition(), f.headYaw(), c.profile()));
        int cx = x;
        for (HandConstraint.Check ch : checks) {
            String s = (ch.ok() ? "✔ " : "✖ ") + ch.requirement();
            int sw = font.width(s) + 8;
            if (cx + sw > x + w) { cx = x; y += 10; }
            g.drawString(font, s, cx, y, ch.ok() ? 0xFF66DD77 : 0xFFFF6666);
            cx += sw;
        }
        y += 12;
        int pct = (int) Math.round(c.recognizer().holdProgress(gd.id()) * 100);
        g.drawString(font, Component.translatable("jjkmod.guide.hold_progress", pct), x, y, 0xFFCCCCCC);
        return y + 16;
    }

    private Map<HandRole, Map<Finger, Boolean>> liveFingers(GestureDefinition gd) {
        Map<HandRole, Map<Finger, Boolean>> out = new EnumMap<>(HandRole.class);
        ClientController c = ClientController.get();
        InputFrame f = c.lastFrame();
        if (c.mode() != InputMode.HAND_TRACKING || f == null) return out;
        HandSide dom = c.profile().dominantHand;
        for (HandRole role : HandRole.values()) {
            HandConstraint hc = gd.either() != null ? (role == HandRole.MAIN ? gd.either() : null) : gd.constraintFor(role);
            if (hc == null) continue;
            HandSide side = role.side(dom);
            var hand = c.profile().normalize(side, f.hand(side));
            Map<Finger, Boolean> m = new EnumMap<>(Finger.class);
            for (Finger fi : Finger.values()) {
                switch (hc.finger(fi)) {
                    case EXTENDED -> m.put(fi, hand.tracked() && hand.curl(fi) <= c.profile().extendedMaxCurl);
                    case CURLED -> m.put(fi, hand.tracked() && hand.curl(fi) >= c.profile().curledMinCurl);
                    case ANY -> { }
                }
            }
            out.put(role, m);
        }
        return out;
    }

    private int section(GuiGraphics g, String headerKey, String body, int x, int y, int w) {
        if (body == null || body.isBlank()) return y;
        g.drawString(font, Component.translatable(headerKey), x, y, 0xFF9FD3FF);
        y += 11;
        for (FormattedCharSequence line : font.split(FormattedText.of(body), w)) {
            g.drawString(font, line, x, y, 0xFFFFFFFF);
            y += 10;
        }
        return y + 5;
    }

    @Override
    public void tick() {
        if (practiceButton != null) updatePractice();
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
