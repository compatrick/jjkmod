package com.jjkmod.client.screen;

import com.jjkmod.core.hardcore.HardcoreRules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.List;

/**
 * The Jujutsu VR ending (spec 16): two voices speak in alternating cyan and green, one line at a time. The waiting
 * ending never mentions Hardcore. The qualifying ending fades to black, shows a red broken heart, HARDCORE UNLOCKED
 * and "Even gods have only one life.", and offers "All right. I will unlock it." Voices need original audio
 * (Phase 9); the exact text is shown until then. Escape leaves the offer waiting (Jujutsu Menu can reopen it).
 */
public final class JujutsuCreditsScreen extends Screen {
    private static final long LINE_MS = 2600;
    private static final int CYAN = 0xFF55FFFF, GREEN = 0xFF55FF55;

    private final boolean qualifying;
    private final List<String> lines;
    private final long start;
    private Button accept;

    public JujutsuCreditsScreen(boolean qualifying) {
        this(qualifying, false);
    }

    /** @param revealNow skip straight to the reveal (reopened from the menu) */
    public JujutsuCreditsScreen(boolean qualifying, boolean revealNow) {
        super(Component.empty());
        this.qualifying = qualifying;
        this.lines = qualifying ? HardcoreRules.QUALIFYING : HardcoreRules.WAITING;
        this.start = Util.getMillis() - (revealNow ? revealAt() + 1500 : 0);
    }

    private long revealAt() {
        return lines.size() * LINE_MS + 2500;
    }

    @Override
    protected void init() {
        if (qualifying) {
            accept = Button.builder(Component.literal(HardcoreRules.ACCEPT), b -> {
                AbilitiesScreen.request("hardcore_accept", "");
                minecraft.setScreen(null);
            }).bounds(width / 2 - 110, height / 2 + 60, 220, 20).build();
            accept.visible = false;
            addRenderableWidget(accept);
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMBIENT_CAVE.value(), 0.6f));
    }

    @Override
    public void tick() {
        long t = Util.getMillis() - start;
        if (qualifying && accept != null) accept.visible = t > revealAt() + 1500;
        if (!qualifying && t > revealAt() + 2000) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xFF000000);
        long t = Util.getMillis() - start;
        if (qualifying && t > revealAt()) {
            renderReveal(g, t - revealAt());
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        int shown = (int) Math.min(lines.size(), t / LINE_MS + 1);
        int lineH = 16;
        int y = height / 2 - shown * lineH / 2;
        for (int i = 0; i < shown; i++) {
            float fade = i == shown - 1 ? Math.min(1f, (t - i * LINE_MS) / 700f) : 1f;
            int alpha = Math.max(8, (int) (fade * 255)) << 24;
            int color = (i % 2 == 0 ? CYAN : GREEN) & 0x00FFFFFF | alpha;
            g.drawCenteredString(font, lines.get(i), width / 2, y + i * lineH, color);
        }
    }

    private void renderReveal(GuiGraphics g, long t) {
        float a = Math.min(1f, t / 1500f);
        int alpha = (int) (a * 255) << 24;
        int cx = width / 2, cy = height / 2 - 30;
        // A red broken heart: two halves of a pixel heart, split by a jagged gap.
        int s = 4;
        String[] heart = {
                " ## ## ",
                "#######",
                "#######",
                " ##### ",
                "  ###  ",
                "   #   "};
        for (int r = 0; r < heart.length; r++) {
            for (int c = 0; c < heart[r].length(); c++) {
                if (heart[r].charAt(c) != '#') continue;
                boolean left = c < 3 || (c == 3 && r % 2 == 0);
                int dx = left ? -3 : 3; // the halves are pulled apart
                int x = cx + (c - 3) * s * 2 + dx, y = cy + r * s * 2;
                g.fill(x - s, y - s, x + s, y + s, alpha | 0xD01020);
            }
        }
        g.pose().pushMatrix();
        g.pose().translate(cx, cy + 62);
        g.pose().scale(2.2f, 2.2f);
        g.drawCenteredString(font, HardcoreRules.UNLOCKED, 0, 0, alpha | 0xFF3030);
        g.pose().popMatrix();
        g.drawCenteredString(font, HardcoreRules.TAGLINE, cx, cy + 88, alpha | 0xBBBBBB);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
