package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.tutorial.OnboardingProgress;
import com.jjkmod.core.tutorial.TutorialStage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The Jujutsu menu: opened by R (desktop), a key bound to controller Grip (Vivecraft), or the pinky emergency gesture.
 * Abilities are added to it in later phases; for now it holds training, guide and comfort settings.
 */
public final class JujutsuMenuScreen extends Screen {
    public JujutsuMenuScreen() {
        super(Component.translatable("jjkmod.menu.title"));
    }

    @Override
    protected void init() {
        ClientController c = ClientController.get();
        int cx = width / 2 - 100;
        int step = 22;
        int y = height / 2 - 70;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.spinner"),
                b -> minecraft.setScreen(new SpinnerScreen(this))).bounds(cx, y - step, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.collection"),
                b -> minecraft.setScreen(new CollectionScreen(this))).bounds(cx + 102, y - step, 98, 20).build());
        // Phase 9: graphics preset (particle density only) and comfort.
        addRenderableWidget(Button.builder(gfxLabel(), b -> {
            com.jjkmod.client.JjkClientConfig.GRAPHICS_PRESET.set(com.jjkmod.client.JjkClientConfig.GRAPHICS_PRESET.get().next());
            com.jjkmod.client.JjkClientConfig.SPEC.save();
            com.jjkmod.client.JjkClientConfig.sendFxPrefs();
            b.setMessage(gfxLabel());
        }).bounds(cx - 112, y + step, 108, 20).build());
        addRenderableWidget(Button.builder(flashLabel(), b -> {
            com.jjkmod.client.JjkClientConfig.REDUCE_FLASHES.set(!com.jjkmod.client.JjkClientConfig.REDUCE_FLASHES.get());
            com.jjkmod.client.JjkClientConfig.SPEC.save();
            com.jjkmod.client.JjkClientConfig.sendFxPrefs();
            b.setMessage(flashLabel());
        }).bounds(cx - 112, y + 2 * step, 108, 20).build());
        // Hand tracking has no inventory button (Vivecraft binds it to a controller button): open it from here.
        // Pressing Minecraft's own inventory key opens the right screen for Survival and Creative alike.
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.inventory"), b -> {
            minecraft.setScreen(null);
            net.minecraft.client.KeyMapping.click(minecraft.options.keyInventory.getKey());
        }).bounds(cx - 112, y - step, 108, 20).build());

        boolean finished = c.onboarding().map(OnboardingProgress::isFinished).orElse(false);
        if (c.activeStage() != null) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.skip_stage"), b -> {
                c.skipCurrentStage(minecraft);
                rebuildWidgets();
            }).bounds(cx, y, 200, 20).build());
        } else if (!finished) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.continue_training"),
                    b -> c.startOnboarding(minecraft)).bounds(cx, y, 200, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.replay_training"),
                    b -> c.replayOnboarding(minecraft)).bounds(cx, y, 200, 20).build());
        }
        y += step;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.skip_training"), b -> {
            c.skipOnboarding(minecraft);
            rebuildWidgets();
        }).bounds(cx, y, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.recalibrate"),
                b -> c.replayStage(minecraft, TutorialStage.CALIBRATION)).bounds(cx + 102, y, 98, 20).build());
        y += step;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.abilities"),
                b -> minecraft.setScreen(new AbilitiesScreen(this))).bounds(cx, y, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.guide"),
                b -> minecraft.setScreen(new HandSignGuideScreen(this))).bounds(cx + 102, y, 98, 20).build());
        y += step;
        // Context actions (shown only when relevant), to the right of the main column.
        int ax = cx + 206;
        int ay = height / 2 - 70;
        if (com.jjkmod.client.ClientProgression.data().rejectionUntil > 0) {
            // Emergency extraction always comes first (spec 2: prioritise emergency extraction).
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.vessel.extract_button"), b -> {
                AbilitiesScreen.request("extract", "");
                onClose();
            }).bounds(cx, height / 2 - 70 - 2 * step, 200, 20).build());
        }
        if (com.jjkmod.client.ClientTraining.active()) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.leave_training"), b -> {
                com.jjkmod.client.ClientTraining.requestLeave();
                onClose();
            }).bounds(ax, ay, 110, 20).build());
            ay += step;
        }
        if (c.activeStage() == com.jjkmod.core.tutorial.TutorialStage.CALIBRATION && c.calibration() != null) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.calibration_skip"), b -> {
                c.skipCalibrationStep();
                onClose();
            }).bounds(cx, height / 2 - 70 - 2 * step, 200, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.hand_debug"), b -> {
            com.jjkmod.client.GestureDebug.toggle();
            onClose();
        }).bounds(ax, ay, 110, 20).build());
        ay += step;
        // Challenge actions (Toji: RCT and the 200% Purple; any Honored One: release a ready Purple).
        String cs = com.jjkmod.client.ClientChallenge.stage();
        if (com.jjkmod.client.ClientChallenge.is("toji") && ("TUTORIAL".equals(cs) || "NEAR_DEATH".equals(cs))) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.use_rct"), b -> {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                        new com.jjkmod.network.Payloads.CastRequest("jjkmod:reverse_cursed_technique"));
                onClose();
            }).bounds(cx, height / 2 - 70 - 2 * step, 200, 20).build());
        }
        if ((com.jjkmod.client.ClientChallenge.is("toji") && "FINISHER".equals(cs))
                || (com.jjkmod.client.ClientChallenge.is("purple") && ("charging".equals(cs) || "ready".equals(cs)))) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.purple200"), b -> {
                AbilitiesScreen.request("purple200", "");
                onClose();
            }).bounds(cx, height / 2 - 70 - 2 * step, 200, 20).build());
        }
        if (com.jjkmod.client.ClientProgression.data().mission != null) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.cancel_mission"), b -> {
                AbilitiesScreen.request("mission_cancel", "");
                onClose();
            }).bounds(ax, ay, 110, 20).build());
            ay += step;
        }
        if (c.activeStage() == com.jjkmod.core.tutorial.TutorialStage.COMBAT && !com.jjkmod.client.ClientTraining.active()) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.combat_drill"), b -> {
                c.retryCombatDrill();
                onClose();
            }).bounds(ax, ay, 110, 20).build());
            ay += step;
        }
        if (c.activeStage() == com.jjkmod.core.tutorial.TutorialStage.CURSED_ENERGY) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.energy_pulse"), b -> {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new com.jjkmod.network.Payloads.TutorialPulse());
            }).bounds(ax, ay, 110, 20).build());
        }
        addRenderableWidget(Button.builder(turnLabel(c), b -> {
            c.toggleTurnMode();
            b.setMessage(turnLabel(c));
        }).bounds(cx, y, 98, 20).build());
        addRenderableWidget(Button.builder(crouchLabel(c), b -> {
            c.locomotion().toggleCrouch();
            b.setMessage(crouchLabel(c));
        }).bounds(cx + 102, y, 98, 20).build());
        y += step;
        if (com.jjkmod.client.ClientProgression.data().form != null) {
            // Leaving a form never depends on re-making its sign (the fox sign is hard for optical tracking).
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.revert_form"), b -> {
                AbilitiesScreen.request("revert_form", "");
                onClose();
            }).bounds(cx - 112, y, 108, 20).build());
        }
        if (com.jjkmod.client.ClientProgression.data().hardcoreOffer) {
            // The qualifying ending was closed early: the offer waits here (only after the reveal).
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.hardcore.offer_button"),
                    b -> minecraft.setScreen(new JujutsuCreditsScreen(true, true))).bounds(cx, height / 2 - 70 - 3 * step, 200, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.god.progress_button"),
                b -> minecraft.setScreen(new GodProgressScreen(this))).bounds(cx + 206, height / 2 + 104, 110, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.vows"),
                b -> minecraft.setScreen(new VowsScreen(this))).bounds(cx + 206, height / 2 + 38, 110, 20).build());
        addRenderableWidget(Button.builder(armLabel(c), b -> {
            c.cycleArmLength();
            b.setMessage(armLabel(c));
        }).bounds(cx + 206, height / 2 + 82, 110, 20).build());
        addRenderableWidget(Button.builder(handLabel(c), b -> {
            c.toggleDominantHand();
            b.setMessage(handLabel(c));
        }).bounds(cx + 206, height / 2 + 60, 110, 20).build());
        addRenderableWidget(Button.builder(prefLabel(c), b -> {
            c.cyclePreference();
            b.setMessage(prefLabel(c));
        }).bounds(cx, y, 200, 20).build());
        y += step;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(cx, y, 200, 20).build());
    }

    private static Component gfxLabel() {
        return Component.translatable("jjkmod.menu.gfx." + com.jjkmod.client.JjkClientConfig.GRAPHICS_PRESET.get().name().toLowerCase());
    }

    private static Component flashLabel() {
        return Component.translatable(com.jjkmod.client.JjkClientConfig.REDUCE_FLASHES.get() ? "jjkmod.menu.flashes_reduced" : "jjkmod.menu.flashes_normal");
    }

    private static Component armLabel(ClientController c) {
        double r = c.profile().reach;
        String key = r < 0.55 ? "jjkmod.menu.arms_short" : r < 0.72 ? "jjkmod.menu.arms_medium" : "jjkmod.menu.arms_long";
        return Component.translatable(key, Math.round(r * 100));
    }

    private static Component handLabel(ClientController c) {
        return Component.translatable(c.profile().dominantHand == com.jjkmod.core.input.HandSide.RIGHT
                ? "jjkmod.menu.hand_right" : "jjkmod.menu.hand_left");
    }

    private static Component turnLabel(ClientController c) {
        CalibrationProfile p = c.profile();
        return p.turnMode == CalibrationProfile.TurnMode.SNAP
                ? Component.translatable("jjkmod.menu.turn_snap", (int) p.snapTurnDegrees)
                : Component.translatable("jjkmod.menu.turn_smooth");
    }

    private static Component crouchLabel(ClientController c) {
        return Component.translatable(c.locomotion().crouchToggled() ? "jjkmod.menu.crouch_on" : "jjkmod.menu.crouch_off");
    }

    private static Component prefLabel(ClientController c) {
        return Component.translatable("jjkmod.menu.input_pref",
                Component.translatable("jjkmod.input.pref." + c.preference().name().toLowerCase()));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ClientController c = ClientController.get();
        g.drawCenteredString(font, title, width / 2, height / 2 - 128, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("jjkmod.menu.mode",
                Component.translatable("jjkmod.input.mode." + c.mode().name().toLowerCase())), width / 2, height / 2 - 114, 0xFF9FD3FF);
        InputCapabilities caps = c.capabilities();
        // The real SteamVR state per hand (D-066), instead of a generic "unavailable".
        Component fingers;
        if (!c.vivecraftInstalled()) {
            fingers = Component.translatable("jjkmod.menu.fingers_none");
        } else {
            var best = com.jjkmod.client.vr.FingerStatus.best();
            fingers = Component.translatable("jjkmod.menu.fingers." + best.name().toLowerCase(),
                    Component.translatable("jjkmod.menu.fingers.hand." + com.jjkmod.client.vr.FingerStatus.left().name().toLowerCase()),
                    Component.translatable("jjkmod.menu.fingers.hand." + com.jjkmod.client.vr.FingerStatus.right().name().toLowerCase()));
        }
        g.drawCenteredString(font, fingers, width / 2, height / 2 - 102, caps.fingerTracking() ? 0xFF9FFF9F : 0xFFFFC080);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
