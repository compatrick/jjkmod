package com.jjkmod.client.screen;

import com.jjkmod.core.gesture.FingerState;
import com.jjkmod.core.gesture.HandConstraint;
import com.jjkmod.core.gesture.MotionKind;
import com.jjkmod.core.gesture.PalmDirection;
import com.jjkmod.core.gesture.Zone;
import com.jjkmod.core.input.Finger;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

/**
 * Animated schematic hand demonstration (spec 2.1) drawn directly from a {@link HandConstraint}, so the picture can
 * never disagree with what the recognizer accepts. Front and side views; fingers ease from a relaxed pose into the
 * target pose on a loop. Detailed 3D hand models are a Phase 9 visual task.
 */
final class HandDiagram {
    private HandDiagram() {}

    static final int WIDTH = 92;
    static final int HEIGHT = 64;

    private static final int SKIN = 0xFFE8C4A0, SKIN_DARK = 0xFFB98E6A, OUTLINE = 0xFF4A3426;
    private static final int OK = 0xFF55DD66, BAD = 0xFFFF5555, ANY = 0xFF8A8A8A, PINCH = 0xFFFFE066;

    /**
     * @param fingerOk per-finger live result (null = no live data), used to colour fingers green/red
     * @param mirror   draw as a left hand
     */
    static void draw(GuiGraphics g, Font font, HandConstraint c, int x, int y, float time, boolean mirror,
                     Map<Finger, Boolean> fingerOk, String label) {
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0x60000000);
        g.drawString(font, label, x + 3, y + 2, 0xFFCCCCCC, false);
        // Ease 0 -> 1 over ~1.2 s, hold, then loop: relaxed -> target.
        float cycle = (time % 60f) / 60f;
        float t = cycle < 0.4f ? cycle / 0.4f : 1f;
        t = t * t * (3 - 2 * t);
        drawFront(g, c, x + 6, y + 14, t, mirror, fingerOk);
        drawSide(g, c, x + 52, y + 14, t, fingerOk);
        drawMarkers(g, font, c, x, y, time);
    }

    private static float targetLength(FingerState s) {
        return switch (s) {
            case EXTENDED -> 18;
            case CURLED -> 5;
            case ANY -> 12;
        };
    }

    private static int fingerColor(Finger f, FingerState s, Map<Finger, Boolean> ok) {
        if (ok != null && ok.containsKey(f)) return ok.get(f) ? OK : BAD;
        return s == FingerState.ANY ? ANY : SKIN;
    }

    /** Palm facing the viewer, fingers pointing up. */
    private static void drawFront(GuiGraphics g, HandConstraint c, int x, int y, float t, boolean mirror,
                                  Map<Finger, Boolean> ok) {
        int palmX = x + 8, palmY = y + 20, palmW = 22, palmH = 22;
        box(g, palmX, palmY, palmW, palmH, SKIN);
        Finger[] order = {Finger.INDEX, Finger.MIDDLE, Finger.RING, Finger.PINKY};
        for (int i = 0; i < 4; i++) {
            Finger f = order[i];
            FingerState s = c.finger(f);
            float len = 12 + (targetLength(s) - 12) * t;
            int fx = mirror ? palmX + palmW - 5 - i * 5 - 1 : palmX + 1 + i * 5 + 1;
            int top = palmY - Math.round(len);
            box(g, fx, top, 4, palmY - top, fingerColor(f, s, ok));
            if (s == FingerState.CURLED && t > 0.8f) g.fill(fx, palmY - 2, fx + 4, palmY, SKIN_DARK);
        }
        // Thumb out to the side.
        FingerState ts = c.finger(Finger.THUMB);
        float tl = 8 + (targetLength(ts) * 0.6f - 8) * t;
        int tx = mirror ? palmX + palmW : palmX - Math.round(tl);
        box(g, tx, palmY + 8, Math.round(tl), 5, fingerColor(Finger.THUMB, ts, ok));
        if (c.pinch() != null && c.pinch() != HandConstraint.NO_PINCH && t > 0.6f) {
            int idx = switch (c.pinch()) { case INDEX -> 0; case MIDDLE -> 1; case RING -> 2; default -> 3; };
            int fx = mirror ? palmX + palmW - 5 - idx * 5 - 1 : palmX + 1 + idx * 5 + 1;
            int thumbTip = mirror ? palmX + palmW + Math.round(tl) : palmX - Math.round(tl);
            // Highlight the touching tips and the gap they close.
            g.fill(Math.min(thumbTip, fx) , palmY + 6, Math.max(thumbTip, fx + 4), palmY + 7, PINCH);
            g.fill(fx, palmY - 3, fx + 4, palmY, PINCH);
        }
    }

    /** Side view: curled fingers hook over, extended fingers stay straight. */
    private static void drawSide(GuiGraphics g, HandConstraint c, int x, int y, float t, Map<Finger, Boolean> ok) {
        int palmX = x + 10, palmY = y + 20;
        box(g, palmX, palmY, 7, 22, SKIN);
        int curled = 0, extended = 0, any = 0;
        for (Finger f : Finger.PINCHABLE) {
            switch (c.finger(f)) {
                case CURLED -> curled++;
                case EXTENDED -> extended++;
                case ANY -> any++;
            }
        }
        boolean mostlyCurled = curled > extended;
        int color = ok == null ? (any == 4 ? ANY : SKIN) : (ok.values().stream().allMatch(b -> b) ? OK : BAD);
        int up = Math.round(18 - (mostlyCurled ? 12 : 0) * t);
        box(g, palmX + 1, palmY - up, 5, up, color);
        if (mostlyCurled && t > 0.5f) {
            int hook = Math.round(6 * t);
            box(g, palmX + 6, palmY - up, hook, 4, color);
            box(g, palmX + 6 + hook - 4, palmY - up + 4, 4, Math.round(5 * t), color);
        }
    }

    private static void drawMarkers(GuiGraphics g, Font font, HandConstraint c, int x, int y, float time) {
        int bx = x + WIDTH - 14, by = y + HEIGHT - 4;
        if (c.palm() != PalmDirection.ANY) {
            String arrow = switch (c.palm()) { case UP -> "↑"; case DOWN -> "↓"; case FORWARD -> "→"; default -> "↔"; };
            g.drawString(font, "palm " + arrow, x + 3, by - 9, 0xFFFFD27F, false);
        }
        if (c.motion() != MotionKind.ANY && ((int) (time / 8) % 2 == 0)) {
            String m = switch (c.motion()) {
                case UP -> "⇧"; case DOWN -> "⇩"; case LATERAL -> "⇄"; case FORWARD -> "⇨"; case STILL -> "■"; default -> "";
            };
            g.drawString(font, m, bx, y + 2, 0xFF9FD3FF, false);
        }
        if (c.zone() != Zone.ANY) {
            // Tiny body with a marker at the zone.
            int cx = x + WIDTH - 8, top = y + 12;
            g.fill(cx - 2, top, cx + 2, top + 4, 0xFF999999);          // head
            g.fill(cx - 3, top + 5, cx + 3, top + 16, 0xFF777777);     // torso
            int my = switch (c.zone()) {
                case EYES, TEMPLE -> top + 1; case MOUTH -> top + 3; case CHEST -> top + 7; case WAIST -> top + 14;
                case FRONT -> top + 9; default -> top + 9;
            };
            int mx = c.zone() == Zone.TEMPLE ? cx + 3 : c.zone() == Zone.FRONT || c.zone() == Zone.EYES || c.zone() == Zone.MOUTH ? cx - 6 : cx - 1;
            g.fill(mx, my, mx + 3, my + 3, 0xFFFF66CC);
        }
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, OUTLINE);
        g.fill(x, y, x + w, y + h, color);
    }
}
