package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.core.input.InputMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Shown before a first finger is eaten (spec 5: teach the extraction before the risk; never introduce new instructions
 * during the countdown). Explains the odds, the countdown and the exact extraction route for the player's input mode.
 */
public final class VesselBriefingScreen extends Screen {
    private final int seconds;

    public VesselBriefingScreen(int seconds) {
        super(Component.translatable("jjkmod.vessel.briefing_title"));
        this.seconds = seconds;
    }

    @Override
    protected void init() {
        int cx = width / 2 - 100, y = height / 2 + 40;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.vessel.eat"), b -> {
            AbilitiesScreen.request("eat_finger", "");
            onClose();
        }).bounds(cx, y, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(cx + 102, y, 98, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 70, 0xFFFF5555);
        InputMode mode = ClientController.get().mode();
        String route = switch (mode) {
            case HAND_TRACKING -> "jjkmod.vessel.route_hands";
            case VR_CONTROLLERS -> "jjkmod.vessel.route_controller";
            case DESKTOP -> "jjkmod.vessel.route_desktop";
        };
        int y = height / 2 - 52;
        for (Component line : new Component[]{Component.translatable("jjkmod.vessel.briefing_odds"),
                Component.translatable("jjkmod.vessel.briefing_countdown", seconds), Component.translatable(route)}) {
            for (FormattedCharSequence l : font.split(line, Math.min(360, width - 40))) {
                g.drawCenteredString(font, l, width / 2, y, 0xFFEEEEEE);
                y += 11;
            }
            y += 4;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

}
