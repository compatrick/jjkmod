package com.jjkmod.client;

import com.jjkmod.core.mission.Missions;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Challenge and mission HUD: the Toji stage with a concise reminder (never new instructions during the countdown),
 * the 200% Purple charge percent, Mahoraga's health, the awakening line, and the active mission's distance.
 */
public final class ChallengeHud {
    private ChallengeHud() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        int w = g.guiWidth();
        int y = 6;
        String route = switch (ClientController.get().mode()) {
            case HAND_TRACKING -> "hands";
            case VR_CONTROLLERS -> "controller";
            case DESKTOP -> "desktop";
        };
        if (ClientChallenge.is("toji")) {
            String st = ClientChallenge.stage();
            if (ClientChallenge.b() > 0 && !"FINISHER".equals(st)) bar(g, w / 2 - 80, y, 160, ClientChallenge.b() / 100f, 0xFF7A1F1F,
                    Component.translatable("entity.jjkmod.toji"), mc);
            y += 16;
            switch (st) {
                case "TUTORIAL" -> center(g, mc, Component.translatable("jjkmod.toji.hud.tutorial_" + route), y, 0xFFFFFFFF);
                case "NEAR_DEATH" -> {
                    int left = ClientChallenge.a();
                    Component t = left < 0 ? Component.translatable("jjkmod.toji.hud.near_death_unlimited")
                            : Component.translatable("jjkmod.toji.hud.near_death", left);
                    big(g, mc, t, g.guiHeight() / 2 - 30, 0xFFFF3030);
                    center(g, mc, Component.translatable("jjkmod.toji.hud.rct_" + route), g.guiHeight() / 2 - 8, 0xFFFFFFFF);
                }
                case "FINISHER" -> center(g, mc, Component.translatable("jjkmod.toji.hud.finisher_" + route), y, 0xFFD6A0FF);
                default -> { }
            }
        } else if (ClientChallenge.is("purple") && ("charging".equals(ClientChallenge.stage()) || "ready".equals(ClientChallenge.stage()))) {
            boolean ready = "ready".equals(ClientChallenge.stage());
            bar(g, w / 2 - 80, y, 160, ClientChallenge.a() / 100f, 0xFF9B30FF,
                    Component.translatable(ready ? "jjkmod.purple.hud_ready" : "jjkmod.purple.hud_charging", ClientChallenge.a()), mc);
            y += 16;
        } else if (ClientChallenge.is("domain")) {
            // stage = "active|clash|stability:<domain id>"; a = seconds left (-1 unlimited); b = own stability %.
            String[] st = ClientChallenge.stage().split(":", 2);
            String id = st.length > 1 ? st[1] : "";
            Component name = Component.translatable("jjkmod.domain.name." + id.substring(id.indexOf(':') + 1));
            Component line = switch (st[0]) {
                case "clash" -> Component.translatable("jjkmod.domain.hud_clash", name);
                case "stability" -> Component.translatable("jjkmod.domain.hud_stability", name, ClientChallenge.b());
                default -> ClientChallenge.a() < 0 ? Component.translatable("jjkmod.domain.hud_unlimited", name)
                        : Component.translatable("jjkmod.domain.hud_active", name, ClientChallenge.a());
            };
            center(g, mc, line, y, "active".equals(st[0]) ? 0xFFE0D0FF : 0xFFFF8080);
            y += 12;
        } else if (ClientChallenge.is("mahoraga")) {
            if ("fight".equals(ClientChallenge.stage())) {
                bar(g, w / 2 - 80, y, 160, ClientChallenge.b() / 100f, 0xFFC8A030, Component.translatable("entity.jjkmod.mahoraga"), mc);
            } else {
                center(g, mc, Component.translatable("jjkmod.mahoraga.hud_ritual"), y, 0xFFFFD040);
            }
            y += 16;
        }
        // The awakening line (6 s fade in/out).
        long since = ClientChallenge.sinceAwakening();
        if (since >= 0 && since < 6000) {
            float alpha = since < 1000 ? since / 1000f : since > 5000 ? (6000 - since) / 1000f : 1f;
            int a = Math.max(8, (int) (alpha * 255)) << 24;
            g.fill(0, 0, w, g.guiHeight(), ((int) (alpha * 0x60)) << 24);
            big(g, mc, Component.translatable("jjkmod.toji.awakening_line"), g.guiHeight() / 2 - 10, a | 0xE0F0FF);
        }
        // Mission tracker.
        Missions.State m = ClientProgression.data().mission;
        if (m != null) {
            double dx = m.x - mc.player.getX(), dz = m.z - mc.player.getZ();
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            String dir = compass(dx, dz);
            Component line = m.spawned
                    ? Component.translatable("jjkmod.mission.hud_active", Component.translatable("jjkmod.mission." + m.grade), m.remaining)
                    : Component.translatable("jjkmod.mission.hud_travel", Component.translatable("jjkmod.mission." + m.grade), dist, dir);
            g.drawString(mc.font, line, w - mc.font.width(line) - 6, 6, 0xFFFFE080);
        }
    }

    private static String compass(double dx, double dz) {
        double ang = Math.toDegrees(Math.atan2(dx, -dz));
        if (ang < 0) ang += 360;
        String[] n = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return n[(int) Math.round(ang / 45) % 8];
    }

    private static void bar(GuiGraphics g, int x, int y, int w, float frac, int color, Component label, Minecraft mc) {
        g.fill(x - 1, y - 1, x + w + 1, y + 7, 0xC0000000);
        g.fill(x, y, x + Math.round(w * Math.max(0, Math.min(1, frac))), y + 6, color);
        g.drawCenteredString(mc.font, label, x + w / 2, y + 8, 0xFFFFFFFF);
    }

    private static void center(GuiGraphics g, Minecraft mc, Component c, int y, int color) {
        g.drawCenteredString(mc.font, c, g.guiWidth() / 2, y, color);
    }

    private static void big(GuiGraphics g, Minecraft mc, Component c, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(g.guiWidth() / 2f, y);
        g.pose().scale(2f, 2f);
        g.drawCenteredString(mc.font, c, 0, 0, color);
        g.pose().popMatrix();
    }

}
