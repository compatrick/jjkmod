package com.jjkmod.client;

import com.jjkmod.core.energy.EnergyBarLayout;
import com.jjkmod.network.Payloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Blue animated cursed-energy bar immediately above the hearts (spec section 13): grows with capacity, drains right
 * to left, ripples while regenerating, darkens when low, stacks layers instead of overflowing, and shows an infinity
 * symbol in Creative. Position and scale are configurable for VR.
 */
public final class EnergyHud {
    private EnergyHud() {}

    public static final int WIDTH = 81;   // same width as the heart row
    public static final int HEIGHT = 5;

    private static float shownEnergy = -1;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        Payloads.EnergySync e = ClientProgression.energy();
        if (!e.infinite() && e.max() <= 0) return; // no innate yet

        int baseX = g.guiWidth() / 2 - 91;
        int baseY = g.guiHeight() - mc.gui.leftHeight - HEIGHT + 2;
        mc.gui.leftHeight += HEIGHT + 3;

        float scale = (float) (double) JjkClientConfig.ENERGY_HUD_SCALE.get();
        g.pose().pushMatrix();
        g.pose().translate(baseX + JjkClientConfig.ENERGY_HUD_OFFSET_X.get(), baseY + JjkClientConfig.ENERGY_HUD_OFFSET_Y.get());
        g.pose().scale(scale, scale);
        float time = (mc.player.tickCount + delta.getGameTimeDeltaPartialTick(false));
        if (e.infinite()) {
            drawInfinite(g, mc, time);
        } else {
            // Ease the displayed value toward the synced one so 4 Hz syncs still animate smoothly.
            if (shownEnergy < 0) shownEnergy = e.energy();
            shownEnergy += (e.energy() - shownEnergy) * 0.25f;
            drawBar(g, mc, EnergyBarLayout.compute(shownEnergy, e.max(), WIDTH), e.focused(), time);
        }
        g.pose().popMatrix();
    }

    private static void drawInfinite(GuiGraphics g, Minecraft mc, float time) {
        g.fill(-1, -1, WIDTH + 1, HEIGHT + 1, 0xC0081428);
        for (int x = 0; x < WIDTH; x++) {
            int c = wave(x, time) ? 0xFF7FD7FF : 0xFF2F8BFF;
            g.fill(x, 0, x + 1, HEIGHT, c);
        }
        g.drawString(mc.font, "∞", WIDTH + 3, -2, 0xFF9FE3FF, true);
    }

    private static void drawBar(GuiGraphics g, Minecraft mc, EnergyBarLayout l, boolean focused, float time) {
        // Track sized to capacity: the bar physically grows as capacity is earned (up to one full row).
        g.fill(-1, -1, l.trackWidth() + 1, HEIGHT + 1, focused ? 0xE04FE0FF : 0xC0081428);
        g.fill(0, 0, l.trackWidth(), HEIGHT, 0xFF0B1D3A);

        int under = l.completeLayers() > 0 ? layerColor(l.completeLayers() - 1, l.low()) : 0;
        if (under != 0) g.fill(0, 0, l.trackWidth(), HEIGHT, under);
        int top = layerColor(l.completeLayers(), l.low());
        for (int x = 0; x < l.fillWidth(); x++) {
            int c = wave(x, time) ? brighten(top) : top;
            g.fill(x, 0, x + 1, HEIGHT, c);
            // Rippling crest on the top row while energy is flowing.
            if (wave(x + 3, time * 1.3f)) g.fill(x, 0, x + 1, 1, 0xFFE6F7FF);
        }
        if (l.low() && ((int) (time / 6) % 2 == 0)) {
            g.fill(0, 0, l.trackWidth(), HEIGHT, 0x50000000); // low-energy pulse
        }
        if (l.totalLayers() > 1) {
            g.drawString(mc.font, "x" + l.totalLayers(), l.trackWidth() + 3, -2, 0xFF9FD3FF, true);
        }
    }

    private static boolean wave(int x, float time) {
        return Math.sin(x * 0.45 - time * 0.25) > 0.55;
    }

    /** Deeper blue for each stacked layer; desaturated when low. */
    private static int layerColor(int layer, boolean low) {
        int[] colors = {0xFF2F8BFF, 0xFF2563D9, 0xFF1C44B0, 0xFF5B3FD9, 0xFF7C3FE0, 0xFF9A3FE6};
        int c = colors[Math.min(layer, colors.length - 1)];
        return low ? darken(c) : c;
    }

    private static int brighten(int c) {
        int r = Math.min(255, ((c >> 16) & 0xFF) + 40), gr = Math.min(255, ((c >> 8) & 0xFF) + 40), b = Math.min(255, (c & 0xFF) + 40);
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    private static int darken(int c) {
        int r = ((c >> 16) & 0xFF) / 2, gr = ((c >> 8) & 0xFF) / 2, b = (c & 0xFF) / 2;
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    /** Reset smoothing when leaving a world. */
    public static void reset() {
        shownEnergy = -1;
    }
}
