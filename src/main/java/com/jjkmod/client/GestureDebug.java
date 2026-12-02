package com.jjkmod.client;

import com.jjkmod.JjkMod;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.gesture.BodyZones;
import com.jjkmod.core.gesture.PalmDirection;
import com.jjkmod.core.input.Finger;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.HandSide;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.math.Vec3d;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/**
 * Hand debug (Jujutsu Menu > Hand debug): an on-screen readout of exactly what the recognizer sees for each hand
 * (calibrated curls, pinches, zone, palm, speed, tracking), which signs matched this tick, which lost to a more
 * specific sign, and what fired; and a CSV recording of the same in {@code jjkmod-hand-debug.csv} so sign problems
 * can be diagnosed from real data instead of guesses.
 */
public final class GestureDebug {
    private GestureDebug() {}

    private static boolean enabled;
    private static BufferedWriter out;

    public static boolean enabled() { return enabled; }

    public static Path file() {
        return FMLPaths.GAMEDIR.get().resolve("jjkmod-hand-debug.csv");
    }

    public static void toggle() {
        enabled = !enabled;
        Minecraft mc = Minecraft.getInstance();
        if (enabled) {
            try {
                out = Files.newBufferedWriter(file(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                out.write("tick,event,hand,conf,thumb,index,middle,ring,pinky,pinch_i,pinch_m,pinch_r,pinch_p,zone,palm,speed,fwd,side,up,matched,blocked\n");
            } catch (IOException e) {
                JjkMod.LOGGER.warn("Hand debug: can't write {}: {}", file(), e.toString());
                out = null;
            }
        } else {
            close();
        }
        if (mc.player != null) {
            mc.player.displayClientMessage(enabled ? Component.translatable("jjkmod.debug.on", file().getFileName().toString())
                    : Component.translatable("jjkmod.debug.off"), false);
        }
    }

    private static void close() {
        if (out == null) return;
        try {
            out.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
        out = null;
    }

    /** Every other tick while enabled: one row per hand. */
    static void tick(ClientController c, InputFrame frame) {
        if (!enabled || out == null || frame == null || c.tick() % 2 != 0) return;
        for (HandSide side : HandSide.values()) write(c, frame, side, "frame");
    }

    /** A sign fired. */
    static void record(ClientController c, InputFrame frame, String gestureId) {
        if (!enabled || out == null || frame == null) return;
        write(c, frame, null, "TRIGGER " + gestureId);
    }

    private static void write(ClientController c, InputFrame frame, HandSide side, String event) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(c.tick()).append(',').append(event).append(',');
            if (side != null) {
                HandFrame h = c.profile().normalize(side, frame.hand(side));
                sb.append(side).append(',').append(f(h.confidence()));
                for (Finger fi : Finger.values()) sb.append(',').append(f(h.curl(fi)));
                for (Finger fi : Finger.PINCHABLE) sb.append(',').append(f(h.pinch(fi)));
                sb.append(',').append(zone(c.profile(), frame, h)).append(',').append(palm(frame, h)).append(',').append(f(h.velocity().length()));
                Vec3d rel = h.position().sub(frame.headPosition());
                sb.append(',').append(f(rel.dot(frame.headForward()))).append(',').append(f(rel.dot(frame.headRight()))).append(',').append(f(rel.y()));
            } else {
                sb.append(",,,,,,,,,,,,,,,,");
            }
            sb.append(',').append(String.join(" ", c.recognizer().lastMatched()).replace(',', ';'))
                    .append(',').append(String.join(" ", c.recognizer().lastBlocked()).replace(',', ';')).append('\n');
            out.write(sb.toString());
            out.flush();
        } catch (IOException e) {
            close();
        }
    }

    private static String zone(CalibrationProfile p, InputFrame frame, HandFrame h) {
        return h.tracked() ? BodyZones.classify(h.position(), frame.headPosition(), frame.headYaw(), p.bodyScale(), p.reachScale()).name() : "-";
    }

    private static String palm(InputFrame frame, HandFrame h) {
        return h.tracked() ? PalmDirection.classify(h.palmNormal(), Vec3d.forwardFromYaw(frame.headYaw())).name() : "-";
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** HUD layer. */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (!enabled) return;
        Minecraft mc = Minecraft.getInstance();
        ClientController c = ClientController.get();
        InputFrame frame = c.lastFrame();
        int x = 4, y = 40;
        g.fill(x - 2, y - 2, x + 250, y + 132, 0xA0000000);
        g.drawString(mc.font, "HAND DEBUG  mode=" + c.mode() + "  calibrated=" + c.profile().calibrated, x, y, 0xFFFFE080);
        y += 11;
        g.drawString(mc.font, "L: " + com.jjkmod.client.vr.FingerStatus.left() + "  R: " + com.jjkmod.client.vr.FingerStatus.right(), x, y, 0xFFAAAAAA);
        y += 11;
        if (frame != null) {
            for (HandSide side : HandSide.values()) {
                HandFrame h = c.profile().normalize(side, frame.hand(side));
                g.drawString(mc.font, String.format(Locale.ROOT, "%s conf %.2f  curl T%.2f I%.2f M%.2f R%.2f P%.2f",
                        side == HandSide.LEFT ? "L" : "R", h.confidence(), h.curl(Finger.THUMB), h.curl(Finger.INDEX),
                        h.curl(Finger.MIDDLE), h.curl(Finger.RING), h.curl(Finger.PINKY)), x, y, 0xFFFFFFFF);
                y += 10;
                g.drawString(mc.font, String.format(Locale.ROOT, "   pinch I%.2f M%.2f R%.2f P%.2f  %s  palm %s  %.1fm/s",
                        h.pinch(Finger.INDEX), h.pinch(Finger.MIDDLE), h.pinch(Finger.RING), h.pinch(Finger.PINKY),
                        zone(c.profile(), frame, h), palm(frame, h), h.velocity().length()), x, y, 0xFFCCCCCC);
                y += 11;
            }
        }
        g.drawString(mc.font, "extended <= " + c.profile().extendedMaxCurl + "   curled >= " + c.profile().curledMinCurl, x, y, 0xFF888888);
        y += 11;
        g.drawString(mc.font, "matching: " + shortIds(c.recognizer().lastMatched()), x, y, 0xFF9FFF9F);
        y += 10;
        g.drawString(mc.font, "lost to a more specific sign: " + shortIds(c.recognizer().lastBlocked()), x, y, 0xFFFF9F9F);
        y += 10;
        String fired = c.lastTriggered();
        g.drawString(mc.font, "fired: " + (fired == null ? "-" : fired), x, y, 0xFFFFFF80);
    }

    private static String shortIds(java.util.Set<String> ids) {
        if (ids.isEmpty()) return "-";
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(id.substring(id.lastIndexOf('/') + 1).replace("jjkmod:", ""));
            if (sb.length() > 60) {
                sb.append("...");
                break;
            }
        }
        return sb.toString();
    }
}
