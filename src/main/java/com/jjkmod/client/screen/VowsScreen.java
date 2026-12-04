package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.vow.VowRules;
import com.jjkmod.network.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Jujutsu Menu > Binding Vows (spec 18). Lists the vows the player knows (every vow in Creative) with the cost and the
 * benefit spelled out; swearing and breaking each go through a confirmation that repeats exactly what will happen.
 * The server decides everything; this screen only asks.
 */
public final class VowsScreen extends Screen {
    private final Screen parent;
    private String shown = "";

    public VowsScreen(Screen parent) {
        super(Component.translatable("jjkmod.vows.title"));
        this.parent = parent;
    }

    static boolean creative() {
        return ClientProgression.creative();
    }

    static List<String> listed() {
        var d = ClientProgression.data();
        List<String> out = new ArrayList<>();
        for (VowRules.Vow v : VowRules.Vow.values()) if (creative() || d.vowsKnown.contains(v.id)) out.add(v.id);
        return out;
    }

    static boolean sworn(String id) {
        return VowRules.active(ClientProgression.data(), creative()).contains(id);
    }

    private String signature() {
        var d = ClientProgression.data();
        return creative() + "|" + d.vowsKnown + "|" + VowRules.active(d, creative());
    }

    @Override
    protected void init() {
        shown = signature();
        int y = 62, x = width / 2 + 110;
        for (String id : listed()) {
            Component name = Component.translatable("jjkmod.vow." + id);
            if (sworn(id)) {
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.vows.break"), b -> minecraft.setScreen(new ConfirmScreen(
                        ok -> confirmed(ok, "vow_break", id),
                        Component.translatable("jjkmod.vows.confirm_break", name),
                        Component.translatable("jjkmod.vows.confirm_break_body"),
                        Component.translatable("jjkmod.vows.break_confirm"), Component.translatable("jjkmod.vows.cancel"))))
                        .bounds(x, y + 4, 80, 20).build());
            } else {
                Component body = Component.translatable("jjkmod.vows.confirm_swear_body",
                        Component.translatable("jjkmod.vow." + id + ".cost"), Component.translatable("jjkmod.vow." + id + ".benefit"));
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.vows.swear"), b -> minecraft.setScreen(new ConfirmScreen(
                        ok -> confirmed(ok, "vow_swear", id),
                        Component.translatable("jjkmod.vows.confirm_swear", name), body,
                        Component.translatable("jjkmod.vows.accept"), Component.translatable("jjkmod.vows.cancel"))))
                        .bounds(x, y + 4, 80, 20).build());
            }
            y += 38;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    private void confirmed(boolean ok, String action, String id) {
        if (ok) ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest(action, id));
        minecraft.setScreen(this);
    }

    @Override
    public void tick() {
        // The server's answer arrives as a progression sync: redraw the buttons when the vows change.
        if (!signature().equals(shown)) rebuildWidgets();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        var d = ClientProgression.data();
        long now = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        g.drawCenteredString(font, title, width / 2, 14, 0xFFE8C8FF);
        g.drawCenteredString(font, Component.translatable("jjkmod.vows.intro"), width / 2, 28, 0xFFAAAAAA);
        if (creative()) g.drawCenteredString(font, Component.translatable("jjkmod.vows.creative"), width / 2, 40, 0xFFFFB070);
        else if (d.vowLockUntil > now) g.drawCenteredString(font, Component.translatable("jjkmod.vows.locked", (d.vowLockUntil - now + 19) / 20), width / 2, 40, 0xFFFF7070);
        List<String> ids = listed();
        if (ids.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("jjkmod.vows.none"), width / 2, 70, 0xFFFFFFFF);
            return;
        }
        int y = 62, x = width / 2 - 200;
        for (String id : ids) {
            boolean on = sworn(id);
            Component name = Component.translatable("jjkmod.vow." + id);
            g.drawString(font, on ? Component.empty().append(name).append("  ").append(Component.translatable("jjkmod.vows.sworn")) : name, x, y, on ? 0xFFFFD86B : 0xFFFFFFFF);
            g.drawString(font, Component.translatable("jjkmod.vow." + id + ".cost"), x + 8, y + 11, 0xFFFF8080);
            g.drawString(font, Component.translatable("jjkmod.vow." + id + ".benefit"), x + 8, y + 21, 0xFF80FF80);
            if (on && !creative()) {
                long left = VowRules.holdLeft(d, id, now);
                if (left > 0) g.drawString(font, Component.translatable("jjkmod.vows.hold", (left + 19) / 20), x + 230, y, 0xFF999999);
            }
            y += 38;
        }
    }
}
