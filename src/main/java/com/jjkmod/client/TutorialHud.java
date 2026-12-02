package com.jjkmod.client;

import com.jjkmod.JjkModClient;
import com.jjkmod.core.calibration.CalibrationSession;
import com.jjkmod.core.tutorial.MovementTutorial;
import com.jjkmod.core.tutorial.TutorialStage;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Top-left HUD panel with the current tutorial step. Draws nothing when no tutorial is running. */
public final class TutorialHud {
    private TutorialHud() {}

    private static final int WIDTH = 230;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        ClientController c = ClientController.get();
        TutorialStage stage = c.activeStage();
        if (stage == null) return;

        Font font = mc.font;
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(Component.translatable("jjkmod.hud.stage", stage.ordinal() + 1, TutorialStage.values().length,
                Component.translatable("jjkmod.tutorial.stage." + stage.name().toLowerCase())).getString(), 0xFFFFD27F));

        if (stage == TutorialStage.CALIBRATION && c.calibration() != null) {
            CalibrationSession s = c.calibration();
            lines.add(new Line(s.instruction(), 0xFFFFFFFF));
            if (s.stepProgress() > 0) lines.add(new Line(bar(s.stepProgress()), 0xFF9FD3FF));
            s.error().ifPresent(e -> lines.add(new Line(e, 0xFFFF7777)));
            if (s.seemsStuck()) {
                lines.add(new Line(net.minecraft.network.chat.Component.translatable("jjkmod.calibration.stuck_hint").getString(), 0xFFFFD080));
            }
        } else if (c.stageTasks() != null) {
            lines.add(new Line(Component.translatable("jjkmod.tutorial.intro." + stage.name().toLowerCase()).getString(), 0xFFDDDDDD));
            String mode = c.mode().name().toLowerCase();
            var tasks = c.stageTasks();
            for (String key : tasks.keys()) {
                boolean done = tasks.isDone(key);
                boolean current = tasks.current().map(key::equals).orElse(false);
                String modeKey = "jjkmod.tutorial.task." + key + "." + mode;
                String text = net.minecraft.client.resources.language.I18n.exists(modeKey)
                        ? Component.translatable(modeKey).getString()
                        : Component.translatable("jjkmod.tutorial.task." + key).getString();
                lines.add(new Line((done ? "[x] " : current ? "> " : "[ ] ") + text,
                        done ? 0xFF77DD77 : current ? 0xFFFFFFFF : 0xFF999999));
            }
        } else if (stage == TutorialStage.MOVEMENT && c.movement() != null) {
            MovementTutorial m = c.movement();
            for (MovementTutorial.Task t : MovementTutorial.Task.values()) {
                boolean done = m.isDone(t);
                boolean current = m.current().map(t::equals).orElse(false);
                String text = (done ? "[x] " : current ? "> " : "[ ] ") + MovementTutorial.instruction(t, c.mode());
                lines.add(new Line(text, done ? 0xFF77DD77 : current ? 0xFFFFFFFF : 0xFF999999));
            }
        }
        lines.add(new Line(Component.translatable("jjkmod.hud.menu_hint",
                JjkModClient.MENU_KEY.getTranslatedKeyMessage()).getString(), 0xFF888888));

        List<Line> wrapped = new ArrayList<>();
        for (Line l : lines) {
            for (FormattedCharSequence seq : font.split(FormattedText.of(l.text), WIDTH - 8)) {
                wrapped.add(new Line(null, l.color, seq));
            }
        }
        int x = 6, y = 6;
        int h = wrapped.size() * 10 + 6;
        g.fill(x, y, x + WIDTH, y + h, 0xA0000000);
        int ly = y + 4;
        for (Line l : wrapped) {
            g.drawString(font, l.seq, x + 4, ly, l.color);
            ly += 10;
        }
    }

    private static String bar(double p) {
        int n = (int) Math.round(Math.max(0, Math.min(1, p)) * 20);
        return "[" + "|".repeat(n) + ".".repeat(20 - n) + "] " + (int) (p * 100) + "%";
    }

    private record Line(String text, int color, FormattedCharSequence seq) {
        Line(String text, int color) {
            this(text, color, null);
        }
    }
}
