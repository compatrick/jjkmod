package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.mission.Missions;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/** Mission board (spec 17): one row per grade with its reward and availability; accept or cancel. */
public final class MissionBoardScreen extends Screen {
    private final Map<String, Integer> readyIn = new HashMap<>();

    public MissionBoardScreen(String data) {
        super(Component.translatable("jjkmod.mission.board"));
        for (String part : data.split(",")) {
            String[] kv = part.split(":");
            if (kv.length == 2) {
                try {
                    readyIn.put(kv[0], Integer.parseInt(kv[1]));
                } catch (NumberFormatException ignored) {
                    // malformed entry: shown as unavailable
                }
            }
        }
    }

    @Override
    protected void init() {
        int x = width / 2 - 160, y = height / 2 - 80;
        Missions.State active = ClientProgression.data().mission;
        for (Missions.Grade g : Missions.Grade.values()) {
            int wait = readyIn.getOrDefault(g.id, -1);
            boolean ok = active == null && wait == 0;
            Component label = wait > 0
                    ? Component.translatable("jjkmod.mission.wait", wait / 60 + 1)
                    : Component.translatable("jjkmod.mission.accept");
            Button b = Button.builder(label, btn -> {
                AbilitiesScreen.request("mission_accept", g.id);
                onClose();
            }).bounds(x + 250, y, 70, 20).build();
            b.active = ok;
            addRenderableWidget(b);
            y += 24;
        }
        if (active != null) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.cancel_mission"), b -> {
                AbilitiesScreen.request("mission_cancel", "");
                onClose();
            }).bounds(width / 2 - 60, y + 4, 120, 20).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 100, 0xFFFFD060);
        int x = width / 2 - 160, y = height / 2 - 80;
        for (Missions.Grade gr : Missions.Grade.values()) {
            g.drawString(font, Component.translatable("jjkmod.mission." + gr.id), x, y + 2, 0xFFFFFFFF);
            g.drawString(font, Component.translatable("jjkmod.mission.desc." + gr.kind, (int) gr.capacity), x, y + 12, 0xFFAAAAAA);
            y += 24;
        }
        if (ClientProgression.data().mission != null) {
            g.drawCenteredString(font, Component.translatable("jjkmod.mission.one_at_a_time"), width / 2, y - 6 + 30, 0xFFFF8080);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
