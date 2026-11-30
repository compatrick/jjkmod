package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.core.calibration.CalibrationSession;
import com.jjkmod.core.input.HandSide;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Choice steps of calibration (handedness, standing/seated). Sampling steps happen in-world with HUD guidance,
 * so this screen closes itself once a choice is made. Escape cancels calibration (never traps the player).
 */
public final class CalibrationScreen extends Screen {
    private boolean choiceMade;

    public CalibrationScreen() {
        super(Component.translatable("jjkmod.calibration.title"));
    }

    @Override
    protected void init() {
        CalibrationSession s = ClientController.get().calibration();
        if (s == null) {
            onClose();
            return;
        }
        int cx = width / 2 - 100;
        int y = height / 2 - 10;
        switch (s.step()) {
            case HANDEDNESS -> {
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.calibration.right_handed"),
                        b -> choose(() -> s.chooseHandedness(HandSide.RIGHT))).bounds(cx, y, 200, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.calibration.left_handed"),
                        b -> choose(() -> s.chooseHandedness(HandSide.LEFT))).bounds(cx, y + 24, 200, 20).build());
            }
            case POSTURE -> {
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.calibration.standing"),
                        b -> choose(() -> s.choosePosture(false))).bounds(cx, y, 200, 20).build());
                addRenderableWidget(Button.builder(Component.translatable("jjkmod.calibration.seated"),
                        b -> choose(() -> s.choosePosture(true))).bounds(cx, y + 24, 200, 20).build());
            }
            default -> {
                // Sampling step: nothing to click. Close and let the HUD guide the player.
                minecraft.setScreen(null);
                return;
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.calibration.cancel"), b -> onClose())
                .bounds(cx, y + 60, 200, 20).build());
    }

    private void choose(Runnable r) {
        choiceMade = true;
        r.run();
        // Rebuild for the next step (or close for sampling / done).
        CalibrationSession s = ClientController.get().calibration();
        if (s != null && !s.isDone()
                && (s.step() == CalibrationSession.Step.HANDEDNESS || s.step() == CalibrationSession.Step.POSTURE)) {
            choiceMade = false;
            rebuildWidgets();
        } else {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void onClose() {
        if (!choiceMade) ClientController.get().cancelStage();
        super.onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        CalibrationSession s = ClientController.get().calibration();
        if (s != null) g.drawCenteredString(font, s.instruction(), width / 2, height / 2 - 40, 0xFFFFD27F);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
