package com.jjkmod.client;

import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.core.training.TrainingSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Top-right panel describing the current training exercise. Hidden when not training. */
public final class TrainingHud {
    private TrainingHud() {}

    private static final int WIDTH = 200;

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientTraining.active() || mc.options.hideGui) return;
        Font font = mc.font;
        List<Component> lines = new ArrayList<>();
        boolean combat = "COMBAT".equals(ClientTraining.str("kind"));
        if ("INNATE".equals(ClientTraining.str("kind"))) {
            String name = com.jjkmod.core.innate.InnateRoster.defaults().get(ClientTraining.str("technique")).map(i -> i.name()).orElse("?");
            lines.add(Component.translatable("jjkmod.traininghud.innate", name));
            lines.add(Component.translatable("jjkmod.traininghud.innate_progress", ClientTraining.num("abilitiesDone"), ClientTraining.num("abilitiesTotal")));
        } else if (combat) {
            lines.add(Component.translatable("jjkmod.traininghud.combat"));
            lines.add(Component.translatable("jjkmod.traininghud.hits", ClientTraining.num("hits"), TrainingSession.COMBAT_HITS));
            lines.add(Component.translatable("jjkmod.traininghud.timed", ClientTraining.num("timedHits"), TrainingSession.COMBAT_TIMED));
            lines.add(Component.translatable("jjkmod.traininghud.defends", ClientTraining.num("defends"), TrainingSession.COMBAT_DEFENDS));
        } else {
            String name = TechniqueRoster.defaults().get(ClientTraining.str("technique")).map(Technique::name).orElse("?");
            lines.add(Component.translatable(Boolean.parseBoolean(ClientTraining.str("preview"))
                    ? "jjkmod.traininghud.preview" : "jjkmod.traininghud.scroll", name));
            String phase = ClientTraining.str("phase");
            if ("PRACTICE".equals(phase)) {
                lines.add(Component.translatable("jjkmod.traininghud.practice",
                        ClientTraining.num("practiceDone"), ClientTraining.num("practiceNeeded")));
            } else if ("OBJECTIVE".equals(phase)) {
                lines.add(Component.translatable("jjkmod.traininghud.objective." + ClientTraining.str("objective")));
            }
            if (ClientTraining.num("failures") > 0) {
                lines.add(Component.translatable("jjkmod.traininghud.attempts", ClientTraining.num("failures") + 1));
            }
        }
        if ("COMPLETE".equals(ClientTraining.str("phase"))) lines.add(Component.translatable("jjkmod.traininghud.complete"));
        if (ClientTraining.lastMessage() != null) lines.add(ClientTraining.lastMessage());
        lines.add(Component.translatable("jjkmod.traininghud.safe"));

        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (Component c : lines) wrapped.addAll(font.split(c, WIDTH - 8));
        int x = g.guiWidth() - WIDTH - 6, y = 6;
        g.fill(x, y, x + WIDTH, y + wrapped.size() * 10 + 6, 0xA0100820);
        int ly = y + 4;
        for (int i = 0; i < wrapped.size(); i++) {
            g.drawString(font, wrapped.get(i), x + 4, ly, i == 0 ? 0xFFC98BFF : 0xFFFFFFFF);
            ly += 10;
        }
    }

}
