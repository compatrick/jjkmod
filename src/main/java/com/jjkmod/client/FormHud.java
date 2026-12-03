package com.jjkmod.client;

import com.jjkmod.core.ability.Forms;
import com.jjkmod.core.spin.ProgressionData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Top-centre indicator for the active transformation or Heavenly Restriction, with the remaining time for timed
 * forms and a warning icon when Totems of Undying are disabled (spec 15).
 */
public final class FormHud {
    private FormHud() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ClientProgression.synced()) return;
        ProgressionData d = ClientProgression.data();
        if (d.rejectionUntil > 0 && mc.level != null) {
            // Red/black rejection warning with the already-taught extraction route (spec 5).
            long left = Math.max(0, d.rejectionUntil - mc.level.getGameTime());
            // Comfort: with reduced flashes the warning overlay is steady instead of flashing.
            boolean flash = !JjkClientConfig.REDUCE_FLASHES.get() && (mc.level.getGameTime() / 5) % 2 == 0;
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), flash ? 0x50300000 : 0x40000000);
            String route = switch (ClientController.get().mode()) {
                case HAND_TRACKING -> "jjkmod.vessel.hud_hands";
                case VR_CONTROLLERS -> "jjkmod.vessel.hud_controller";
                case DESKTOP -> "jjkmod.vessel.hud_desktop";
            };
            int cy = g.guiHeight() / 2 - 30;
            g.pose().pushMatrix();
            g.pose().translate(g.guiWidth() / 2f, cy);
            g.pose().scale(2f, 2f);
            g.drawCenteredString(mc.font, Component.translatable("jjkmod.vessel.hud_title", String.format("%.1f", left / 20.0)), 0, 0, 0xFFFF3030);
            g.pose().popMatrix();
            g.drawCenteredString(mc.font, Component.translatable(route), g.guiWidth() / 2, cy + 24, 0xFFFFFFFF);
            return;
        }
        Component line = null;
        int color = 0xFFFFFFFF;
        boolean totemOff = false;
        if (d.restricted) {
            line = Component.translatable("jjkmod.hud.restriction");
            color = 0xFFB0B0B0;
        } else if (d.form != null) {
            Forms.Form f = Forms.defaults().get(d.form).orElse(null);
            if (f == null) return;
            var mode = ClientProgression.creative() ? com.jjkmod.core.energy.CursedEnergy.Mode.CREATIVE
                    : (mc.level != null && mc.level.getLevelData().isHardcore() ? com.jjkmod.core.energy.CursedEnergy.Mode.HARDCORE
                    : com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL);
            int dur = f.duration(mode);
            if (dur > 0 && mc.level != null) {
                long left = Math.max(0, d.formSince + dur * 20L - mc.level.getGameTime()) / 20;
                line = Component.translatable("jjkmod.hud.form_timed", f.name(), left / 60, String.format("%02d", left % 60));
            } else {
                line = Component.translatable("jjkmod.hud.form", f.name());
            }
            color = f.major() ? 0xFFFF6060 : 0xFFFFC870;
            totemOff = f.major();
        }
        if (line == null) return;
        int w = mc.font.width(line) + (totemOff ? 70 : 10);
        int x = g.guiWidth() / 2 - w / 2, y = 4;
        g.fill(x, y, x + w, y + 13, 0x90000000);
        g.drawString(mc.font, line, x + 5, y + 3, color);
        if (totemOff) g.drawString(mc.font, Component.translatable("jjkmod.hud.totem_off"), x + w - 65, y + 3, 0xFFFF5555);
    }
}
