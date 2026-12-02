package com.jjkmod.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * The Divine Token scene (spec 9). "awaken": a golden medallion-style token whose eyes open amid purple energy,
 * with the line exactly "You have awakened me." "reject": the same token, eyes closed and dim light, "So you do not
 * choose me." Phase 7 adds "awaken_legit" (permanent unlock), "ascension" / "ascension_test" ("You have transcended
 * mortality.") and "mortal" (red eyes: "You have surpassed my expectations. But even I cannot grant you another
 * life."). Voice lines need original/licensed audio (Phase 9); the exact text is shown until then.
 * Click or Escape to dismiss; closes itself after a few seconds.
 */
public final class DivineTokenScreen extends Screen {
    private static final long DURATION_MS = 6500;
    private final boolean awaken;
    private final String kind;
    private final long start = Util.getMillis();

    public DivineTokenScreen(boolean awaken) {
        this(awaken ? "awaken" : "reject");
    }

    public DivineTokenScreen(String kind) {
        super(Component.literal(switch (kind) {
            case "reject" -> "So you do not choose me.";
            case "ascension", "ascension_test" -> "You have transcended mortality.";
            case "mortal" -> "You have surpassed my expectations. But even I cannot grant you another life.";
            default -> "You have awakened me.";
        }));
        this.kind = kind;
        this.awaken = !"reject".equals(kind);
    }

    @Override
    protected void init() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                awaken ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BEACON_DEACTIVATE, awaken ? 0.8f : 0.6f));
    }

    @Override
    public void tick() {
        if (Util.getMillis() - start > DURATION_MS) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = Math.min(1f, (Util.getMillis() - start) / 1500f);
        int bg = awaken ? (int) (0xC0 * t) << 24 | 0x0A0418 : (int) (0xD0 * t) << 24;
        g.fill(0, 0, width, height, bg);

        int cx = width / 2, cy = height / 2 - 10;
        int r = Math.min(width, height) / 5;
        int gold = awaken ? 0xFFE8B84A : 0xFF6E5A2C;
        int goldDark = awaken ? 0xFF9C7224 : 0xFF3E321A;
        // Medallion: concentric filled discs approximated with horizontal spans.
        disc(g, cx, cy, r + 4, goldDark);
        disc(g, cx, cy, r, gold);
        disc(g, cx, cy, (int) (r * 0.78), goldDark);
        disc(g, cx, cy, (int) (r * 0.72), gold);
        // Rim studs.
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI * 2 / 16;
            int sx = cx + (int) (Math.cos(a) * (r - 4)), sy = cy + (int) (Math.sin(a) * (r - 4));
            g.fill(sx - 2, sy - 2, sx + 2, sy + 2, goldDark);
        }
        // Eyes: open with a purple glow (awaken), shut lines (reject).
        float open = awaken ? Mth.clamp((Util.getMillis() - start - 900) / 1200f, 0f, 1f) : 0f;
        int ew = r / 3, ey = cy - r / 6;
        for (int side = -1; side <= 1; side += 2) {
            int ex = cx + side * r / 3;
            int h = Math.max(1, (int) (ew * 0.5f * open));
            g.fill(ex - ew / 2, ey - 1, ex + ew / 2, ey + 1, 0xFF2A1A08);
            if (open > 0) {
                g.fill(ex - ew / 2, ey - h / 2, ex + ew / 2, ey + h / 2, 0xFFF5F0FF);
                int pr = Math.max(1, h / 3);
                g.fill(ex - pr, ey - pr, ex + pr, ey + pr, "mortal".equals(kind) ? 0xFFE01020 : 0xFF9B30FF);
            }
        }
        if (awaken) {
            // Purple energy wisps orbiting the token.
            long now = Util.getMillis();
            for (int i = 0; i < 40; i++) {
                double a = i * 0.61 + now / 700.0;
                double rr = r * (1.15 + 0.25 * Math.sin(now / 400.0 + i));
                int px = cx + (int) (Math.cos(a) * rr), py = cy + (int) (Math.sin(a) * rr * 0.9);
                g.fill(px - 1, py - 1, px + 2, py + 2, 0xC0A040FF);
            }
        }
        float textAlpha = Mth.clamp((Util.getMillis() - start - (awaken ? 1800 : 900)) / 800f, 0f, 1f);
        if (textAlpha > 0.05f) {
            int a = (int) (textAlpha * 255) << 24;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy + r + 24);
            g.pose().scale(1.6f, 1.6f);
            g.drawCenteredString(font, title, 0, 0, a | (awaken ? 0xFFE6A0 : 0xBBBBBB));
            g.pose().popMatrix();
            if (awaken) {
                String note = switch (kind) {
                    case "awaken_legit" -> "jjkmod.divine.legit_note";
                    case "ascension" -> "jjkmod.divine.ascension_note";
                    case "ascension_test" -> "jjkmod.divine.ascension_test_note";
                    case "mortal" -> "jjkmod.divine.mortal_note";
                    default -> "jjkmod.divine.awaken_note";
                };
                g.drawCenteredString(font, Component.translatable(note), cx, cy + r + 46, a | 0xAAAAAA);
            } else {
                g.drawCenteredString(font, Component.translatable("jjkmod.divine.reject_note"), cx, cy + r + 46, a | 0x888888);
            }
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt((double) r * r - dy * dy);
            g.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, color);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
