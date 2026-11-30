package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.core.innate.Grade;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.SpinConfig;
import com.jjkmod.network.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Random;

/**
 * Innate spinner (spec section 3): unlimited free spins, cinematic grade reveal and the purple pity bar.
 * Results come from the server; the reel animation is purely cosmetic and can be skipped by clicking Spin again.
 */
public final class SpinnerScreen extends Screen {
    private enum State { IDLE, WAITING, ROLLING, REVEAL }

    private static final long ROLL_MS = 2200;
    private static final long TIMEOUT_MS = 4000;

    private final Screen parent;
    private final InnateRoster roster = InnateRoster.defaults();
    private final List<Innate> reelPool = roster.all().stream().filter(Innate::spinnable).toList();
    private final Random cosmetic = new Random();
    private final int hardPity = SpinConfig.defaults().hardPity;
    private final int softPity = SpinConfig.defaults().softPityStart;

    private State state = State.IDLE;
    private long stateStart;
    private long seenCounter;
    private Payloads.SpinResult result;
    private Innate reelShown;
    private long nextReelSwap;
    private Button spinButton;
    private Button targetButton;
    private Component status;

    public SpinnerScreen(Screen parent) {
        super(Component.translatable("jjkmod.spinner.title"));
        this.parent = parent;
        this.seenCounter = ClientProgression.resultCounter();
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int by = height - 52;
        spinButton = addRenderableWidget(Button.builder(Component.translatable("jjkmod.spinner.spin"), b -> onSpinClicked())
                .bounds(cx - 100, by, 200, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.spinner.collection"),
                b -> minecraft.setScreen(new CollectionScreen(this))).bounds(cx - 100, by + 24, 64, 20).build());
        targetButton = addRenderableWidget(Button.builder(targetLabel(),
                b -> minecraft.setScreen(new PityTargetScreen(this))).bounds(cx - 32, by + 24, 64, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(cx + 36, by + 24, 64, 20).build());
        updateButtons();
    }

    private Component targetLabel() {
        return Component.translatable("jjkmod.spinner.target_button");
    }

    private void onSpinClicked() {
        if (!ClientProgression.synced()) {
            status = Component.translatable("jjkmod.spinner.not_synced");
            return;
        }
        if (state == State.ROLLING) {
            setState(State.REVEAL); // skip the animation
            return;
        }
        if (state == State.WAITING) return;
        result = null;
        status = null;
        ClientProgression.requestSpin();
        setState(State.WAITING);
    }

    private void setState(State s) {
        state = s;
        stateStart = Util.getMillis();
        if (s == State.REVEAL && result != null) playRevealSound();
        updateButtons();
    }

    private void updateButtons() {
        if (spinButton == null) return;
        spinButton.active = state != State.WAITING && ClientProgression.synced();
        spinButton.setMessage(Component.translatable(state == State.ROLLING ? "jjkmod.spinner.skip" : "jjkmod.spinner.spin"));
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        if (state == State.WAITING) {
            if (ClientProgression.resultCounter() != seenCounter) {
                seenCounter = ClientProgression.resultCounter();
                result = ClientProgression.lastResult();
                setState(State.ROLLING);
            } else if (now - stateStart > TIMEOUT_MS) {
                status = Component.translatable("jjkmod.spinner.timeout");
                setState(State.IDLE);
            }
        } else if (state == State.ROLLING && now - stateStart >= ROLL_MS) {
            setState(State.REVEAL);
        }
        targetButton.setMessage(targetLabel());
    }

    private void playRevealSound() {
        Grade g = roster.get(result.innateId()).map(Innate::grade).orElse(Grade.GRADE_4);
        var sound = switch (g) {
            case SPECIAL -> SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
            case GRADE_1 -> SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2f);
            default -> SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f + g.ordinal() * 0.1f);
        };
        minecraft.getSoundManager().play(sound);
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = width / 2;
        g.drawCenteredString(font, title, cx, 12, 0xFFFFFFFF);
        ClientProgression.equipped().ifPresentOrElse(
                i -> g.drawCenteredString(font, Component.translatable("jjkmod.spinner.equipped",
                        Component.literal(i.name()).withColor(i.grade().color())), cx, 26, 0xFFAAAAAA),
                () -> g.drawCenteredString(font, Component.translatable("jjkmod.spinner.no_innate"), cx, 26, 0xFFAAAAAA));

        renderReel(g, cx, height / 2 - 40);
        renderPity(g, cx, height - 80);

        if (status != null) g.drawCenteredString(font, status, cx, height - 92, 0xFFFF7777);
        if (ClientProgression.creative()) {
            g.drawCenteredString(font, Component.translatable("jjkmod.spinner.creative_note"), cx, 38, 0xFFFFAA55);
        }
    }

    private void renderReel(GuiGraphics g, int cx, int cy) {
        int w = 220, h = 44;
        long now = Util.getMillis();
        Innate shown = null;
        int color = 0xFF3A3A4A;
        float flash = 0;
        if (state == State.ROLLING) {
            // Decelerating reel: swaps get slower as the roll nears its end.
            float t = Math.min(1f, (now - stateStart) / (float) ROLL_MS);
            long interval = (long) (40 + 260 * t * t);
            if (reelShown == null || now >= nextReelSwap) {
                reelShown = reelPool.get(cosmetic.nextInt(reelPool.size()));
                nextReelSwap = now + interval;
            }
            shown = reelShown;
        } else if (state == State.REVEAL && result != null) {
            shown = roster.get(result.innateId()).orElse(null);
            flash = Math.max(0, 1f - (now - stateStart) / 900f);
        }

        if (state == State.REVEAL && shown != null) {
            color = shown.grade().color();
            // Cinematic flash in the grade colour, fading out.
            int a = (int) (flash * 0x90);
            if (a > 0) g.fill(0, 0, width, height, (a << 24) | (color & 0xFFFFFF));
            if (shown.grade() == Grade.SPECIAL || shown.grade() == Grade.GRADE_1) drawSparkles(g, cx, cy, color, now);
        }
        g.fill(cx - w / 2 - 2, cy - h / 2 - 2, cx + w / 2 + 2, cy + h / 2 + 2, color);
        g.fill(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, 0xF0101018);

        switch (state) {
            case IDLE -> g.drawCenteredString(font, Component.translatable("jjkmod.spinner.ready"), cx, cy - 4, 0xFFCCCCCC);
            case WAITING -> g.drawCenteredString(font, "...", cx, cy - 4, 0xFFCCCCCC);
            case ROLLING -> {
                if (shown != null) g.drawCenteredString(font, shown.name(), cx, cy - 4, 0xFFEEEEEE);
            }
            case REVEAL -> {
                if (shown == null) break;
                g.pose().pushMatrix();
                g.pose().translate(cx, cy - 12);
                g.pose().scale(1.6f, 1.6f);
                g.drawCenteredString(font, shown.name(), 0, 0, shown.grade().color());
                g.pose().popMatrix();
                g.drawCenteredString(font, shown.grade().display(), cx, cy + 6, shown.grade().color());
                Component tag = result.isNew()
                        ? Component.translatable(result.creative() ? "jjkmod.spinner.new_creative" : "jjkmod.spinner.new")
                        : Component.translatable("jjkmod.spinner.duplicate");
                g.drawCenteredString(font, tag, cx, cy + h / 2 + 6, result.isNew() ? 0xFF77FF77 : 0xFFAAAAAA);
                if (result.hardPity()) {
                    g.drawCenteredString(font, Component.translatable("jjkmod.spinner.pity_reward"), cx, cy + h / 2 + 18, 0xFFC98BFF);
                }
            }
        }
    }

    private void drawSparkles(GuiGraphics g, int cx, int cy, int color, long now) {
        Random r = new Random(stateStart);
        for (int i = 0; i < 24; i++) {
            double ang = r.nextDouble() * Math.PI * 2 + now / 1500.0;
            double dist = 70 + r.nextDouble() * 60 + Math.sin(now / 300.0 + i) * 6;
            int x = cx + (int) (Math.cos(ang) * dist * 1.6), y = cy + (int) (Math.sin(ang) * dist * 0.6);
            int s = 1 + r.nextInt(2);
            g.fill(x - s, y - s, x + s, y + s, 0xC0000000 | (color & 0xFFFFFF));
        }
    }

    private void renderPity(GuiGraphics g, int cx, int y) {
        ProgressionData d = ClientProgression.data();
        boolean creative = ClientProgression.creative();
        int pity = creative ? d.creativePity : d.pity;
        int w = 200;
        int x0 = cx - w / 2;
        int fill = (int) Math.round(w * Math.min(1.0, pity / (double) hardPity));
        g.fill(x0 - 1, y - 1, x0 + w + 1, y + 7, 0xFF2A1240);
        g.fill(x0, y, x0 + w, y + 6, 0xFF140820);
        g.fill(x0, y, x0 + fill, y + 6, 0xFFB45CFF);
        int soft = x0 + (int) Math.round(w * softPity / (double) hardPity);
        g.fill(soft, y - 2, soft + 1, y + 8, 0xFFFFFFFF);
        Component label = Component.translatable("jjkmod.spinner.pity", pity, hardPity);
        if (creative) label = Component.translatable("jjkmod.spinner.pity_creative", label);
        g.drawCenteredString(font, label, cx, y - 11, 0xFFD9B3FF);
        String target = d.pityTarget == null ? null : roster.get(d.pityTarget).map(Innate::name).orElse(null);
        g.drawCenteredString(font, target == null
                ? Component.translatable("jjkmod.spinner.no_target")
                : Component.translatable("jjkmod.spinner.target", target), cx, y + 10, 0xFF9A86B3);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
