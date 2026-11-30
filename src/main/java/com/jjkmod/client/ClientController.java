package com.jjkmod.client;

import com.jjkmod.JjkMod;
import com.jjkmod.JjkModClient;
import com.jjkmod.client.screen.CalibrationScreen;
import com.jjkmod.client.screen.CollectionScreen;
import com.jjkmod.client.screen.JujutsuMenuScreen;
import com.jjkmod.client.screen.OnboardingOfferScreen;
import com.jjkmod.client.vr.VivecraftCompat;
import com.jjkmod.core.calibration.CalibrationProfile;
import com.jjkmod.core.calibration.CalibrationSession;
import com.jjkmod.core.gesture.GestureEvent;
import com.jjkmod.core.gesture.GestureRecognizer;
import com.jjkmod.core.gesture.GestureRegistry;
import com.jjkmod.core.input.HandFrame;
import com.jjkmod.core.input.InputCapabilities;
import com.jjkmod.core.input.InputFrame;
import com.jjkmod.core.input.InputMode;
import com.jjkmod.core.input.InputModeSelector;
import com.jjkmod.core.input.InputProvider;
import com.jjkmod.core.locomotion.LocomotionController;
import com.jjkmod.core.locomotion.MoveIntent;
import com.jjkmod.core.tutorial.MovementTutorial;
import com.jjkmod.core.tutorial.OnboardingProgress;
import com.jjkmod.core.tutorial.TutorialStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Client-side orchestrator: polls the input provider, picks the input mode, runs gesture recognition and
 * locomotion, and drives the onboarding tutorial. One instance per client.
 */
public final class ClientController {
    private static ClientController instance;

    public static ClientController get() {
        if (instance == null) instance = new ClientController();
        return instance;
    }

    private final ProfileStore store = new ProfileStore();
    private final GestureRegistry registry = GestureRegistry.loadDefault();
    private final Optional<InputProvider> vr = VivecraftCompat.create();
    private final InputModeSelector selector = new InputModeSelector();
    private CalibrationProfile profile = store.loadCalibration();
    private final GestureRecognizer recognizer = new GestureRecognizer(registry, profile);
    private final LocomotionController locomotion = new LocomotionController(profile);

    private UUID profileId;
    private OnboardingProgress onboarding;
    private boolean offerShownThisSession;
    /** True while running the full onboarding sequence (stages chain); false for a single replayed stage. */
    private boolean onboardingRun;

    private TutorialStage activeStage;
    private CalibrationSession calibration;
    private MovementTutorial movement;

    private MoveIntent intent = MoveIntent.NONE;
    private boolean focusSent;
    private boolean spinnerOnJoin;
    private InputFrame lastFrame;
    private long tick;
    private Vec3 lastPos;
    private float lastYaw;

    private ClientController() {
        selector.setPreference(profile.inputPreference);
        JjkMod.LOGGER.info("Jujutsu VR input: Vivecraft {}, {} gestures loaded", vr.isPresent() ? "present" : "absent",
                registry.size());
    }

    // ------------------------------------------------------------------ accessors for UI

    public GestureRegistry registry() { return registry; }
    public CalibrationProfile profile() { return profile; }
    public InputMode mode() { return selector.current(); }
    public InputModeSelector.Preference preference() { return selector.preference(); }
    public InputCapabilities capabilities() { return currentCaps(); }
    public LocomotionController locomotion() { return locomotion; }
    public Optional<OnboardingProgress> onboarding() { return Optional.ofNullable(onboarding); }
    public TutorialStage activeStage() { return activeStage; }
    public CalibrationSession calibration() { return calibration; }
    public MovementTutorial movement() { return movement; }
    public boolean vivecraftInstalled() { return vr.isPresent(); }

    // ------------------------------------------------------------------ tick

    public void onClientTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) {
            onLeftWorld();
            return;
        }
        tick++;
        ensureProfileLoaded(mc);

        InputCapabilities caps = currentCaps();
        InputFrame frame = vr.map(p -> p.poll(tick)).orElse(null);
        lastFrame = frame;
        boolean handsTracked = frame != null && (usable(frame.left()) || usable(frame.right()));
        InputMode mode = selector.update(caps, handsTracked);
        if (selector.changedLastUpdate()) {
            recognizer.reset(frame);
            locomotion.stopAll();
            player.displayClientMessage(Component.translatable("jjkmod.input.mode_changed",
                    Component.translatable("jjkmod.input.mode." + mode.name().toLowerCase())), true);
        }

        if (mode.usesGestures() && frame != null && mc.screen == null) {
            List<GestureEvent> events = recognizer.update(frame, null);
            intent = locomotion.update(frame, events, recognizer.trackingLostThisTick());
            for (GestureEvent e : events) {
                if (e.kind() == GestureEvent.Kind.TRIGGERED && e.is("jjkmod:emergency_menu")) openMenu(mc);
            }
            if (intent.turnDegrees() != 0) player.setYRot(player.getYRot() + (float) intent.turnDegrees());
        } else {
            if (intent != MoveIntent.NONE) {
                recognizer.reset(frame);
                locomotion.stopAll();
            }
            intent = MoveIntent.NONE;
        }

        while (JjkModClient.MENU_KEY.consumeClick()) openMenu(mc);
        while (JjkModClient.COLLECTION_KEY.consumeClick()) mc.setScreen(new CollectionScreen(null));

        // Focused recharge: both-palms gesture (hand tracking) or held key. Sent only on change; server verifies stillness.
        boolean focusing = mc.screen == null && (mode.usesGestures()
                ? recognizer.isActive("jjkmod:focused_recharge")
                : JjkModClient.FOCUS_KEY.isDown());
        if (focusing != focusSent) {
            focusSent = focusing;
            ClientProgression.sendFocus(focusing);
        }

        tickTutorial(mc, player, frame);

        if (spinnerOnJoin && ClientProgression.synced() && mc.screen == null && player.tickCount > 20) {
            spinnerOnJoin = false;
            ClientProgression.openSpinner(mc);
        } else if (onboarding != null && !onboarding.offered && !offerShownThisSession && mc.screen == null
                && player.tickCount > 40) {
            offerShownThisSession = true;
            mc.setScreen(new OnboardingOfferScreen());
        }
    }

    /** Title-screen spinner shortcut: open the spinner as soon as the chosen world is joined and synced. */
    public void openSpinnerOnNextJoin() {
        spinnerOnJoin = true;
    }

    /** Applies gesture locomotion to the vanilla input. Only in hand-tracking mode, so desktop/VR controls are untouched. */
    public void applyMovement(ClientInput input) {
        if (selector.current() != InputMode.HAND_TRACKING) return;
        MoveIntent m = intent;
        Input k = input.keyPresses;
        // moveVector: x = left strafe, y = forward (made public via accesstransformer.cfg).
        input.moveVector = new Vec2((float) -m.strafeRight(), (float) m.forward());
        input.keyPresses = new Input(m.forward() > 0, m.forward() < 0, m.strafeRight() < 0, m.strafeRight() > 0,
                k.jump() || m.jump(), k.shift() || m.crouch(), k.sprint() || m.sprint());
    }

    private void tickTutorial(Minecraft mc, LocalPlayer player, InputFrame frame) {
        Vec3 pos = player.position();
        float yaw = player.getYRot();
        double moved = lastPos == null ? 0 : Math.sqrt(Math.pow(pos.x - lastPos.x, 2) + Math.pow(pos.z - lastPos.z, 2));
        double yawDelta = lastPos == null ? 0 : Math.abs(Mth.wrapDegrees(yaw - lastYaw));
        lastPos = pos;
        lastYaw = yaw;

        if (activeStage == TutorialStage.CALIBRATION && calibration != null) {
            if (frame != null) calibration.feed(frame);
            if (calibration.isDone()) {
                finishCalibration(mc);
            } else if (mc.screen == null && isChoiceStep(calibration.step())) {
                mc.setScreen(new CalibrationScreen());
            }
        } else if (activeStage == TutorialStage.MOVEMENT && movement != null) {
            // Observe what the player actually did, whatever the input mode.
            Vec2 mv = player.input.getMoveVector();
            Input k = player.input.keyPresses;
            MoveIntent observed = new MoveIntent(mv.y, -mv.x, player.isSprinting(), k.jump(), player.isCrouching(), 0);
            movement.tick(observed, moved, yawDelta);
            if (movement.isComplete()) completeStage(mc, TutorialStage.MOVEMENT);
        }
    }

    private static boolean isChoiceStep(CalibrationSession.Step s) {
        return s == CalibrationSession.Step.HANDEDNESS || s == CalibrationSession.Step.POSTURE;
    }

    // ------------------------------------------------------------------ tutorial control (called by UI)

    /** Starts (or continues) the onboarding sequence at the next unfinished stage. */
    public void startOnboarding(Minecraft mc) {
        if (onboarding == null) return;
        onboarding.offered = true;
        onboardingRun = true;
        saveOnboarding();
        Optional<TutorialStage> next = onboarding.next();
        if (next.isEmpty()) {
            onboardingRun = false;
            msg(mc, "jjkmod.tutorial.all_done");
            return;
        }
        startStage(mc, next.get());
    }

    public void replayOnboarding(Minecraft mc) {
        if (onboarding == null) return;
        onboarding.replayAll();
        startOnboarding(mc);
    }

    /** Runs a single stage on its own (e.g. "Recalibrate"). */
    public void replayStage(Minecraft mc, TutorialStage stage) {
        if (onboarding == null) return;
        onboardingRun = false;
        startStage(mc, stage);
    }

    public void skipOnboarding(Minecraft mc) {
        if (onboarding == null) return;
        onboarding.skipAll();
        saveOnboarding();
        stopStage();
        msg(mc, "jjkmod.tutorial.skipped");
    }

    /** "Later": don't ask again this session, ask again next time. */
    public void postponeOnboarding() {
        offerShownThisSession = true;
    }

    /** Abandons the running stage without skipping it (it will be offered again). */
    public void cancelStage() {
        if (activeStage == null) return;
        stopStage();
        onboardingRun = false;
        if (onboarding != null) {
            onboarding.sanitize(); // IN_PROGRESS -> NOT_STARTED
            saveOnboarding();
        }
    }

    public void skipCurrentStage(Minecraft mc) {
        if (onboarding == null || activeStage == null) return;
        TutorialStage s = activeStage;
        onboarding.skip(s);
        saveOnboarding();
        stopStage();
        if (onboardingRun) startOnboarding(mc);
    }

    private void startStage(Minecraft mc, TutorialStage stage) {
        stopStage();
        activeStage = stage;
        onboarding.start(stage);
        saveOnboarding();
        switch (stage) {
            case CALIBRATION -> {
                calibration = new CalibrationSession(currentCaps(), profile);
                mc.setScreen(new CalibrationScreen());
            }
            case MOVEMENT -> {
                movement = new MovementTutorial();
                mc.setScreen(null);
            }
            default -> stopStage();
        }
    }

    private void finishCalibration(Minecraft mc) {
        profile = calibration.result();
        profile.inputPreference = selector.preference();
        store.saveCalibration(profile);
        recognizer.setProfile(profile);
        locomotion.setProfile(profile);
        recognizer.reset(lastFrame);
        locomotion.stopAll();
        completeStage(mc, TutorialStage.CALIBRATION);
    }

    private void completeStage(Minecraft mc, TutorialStage stage) {
        onboarding.complete(stage);
        saveOnboarding();
        stopStage();
        msg(mc, "jjkmod.tutorial.stage_done", Component.translatable("jjkmod.tutorial.stage." + stage.name().toLowerCase()));
        if (onboardingRun) startOnboarding(mc);
    }

    private void stopStage() {
        activeStage = null;
        calibration = null;
        movement = null;
    }

    // ------------------------------------------------------------------ settings (called by UI)

    public void cyclePreference() {
        InputModeSelector.Preference[] all = InputModeSelector.Preference.values();
        InputModeSelector.Preference next = all[(selector.preference().ordinal() + 1) % all.length];
        selector.setPreference(next);
        profile.inputPreference = next;
        store.saveCalibration(profile);
    }

    public void toggleTurnMode() {
        profile.turnMode = profile.turnMode == CalibrationProfile.TurnMode.SNAP
                ? CalibrationProfile.TurnMode.SMOOTH : CalibrationProfile.TurnMode.SNAP;
        store.saveCalibration(profile);
    }

    public void openMenu(Minecraft mc) {
        recognizer.reset(lastFrame);
        locomotion.stopAll();
        intent = MoveIntent.NONE;
        mc.setScreen(new JujutsuMenuScreen());
    }

    // ------------------------------------------------------------------ helpers

    private InputCapabilities currentCaps() {
        return vr.map(InputProvider::capabilities).orElse(InputCapabilities.NONE).union(InputCapabilities.DESKTOP);
    }

    private boolean usable(HandFrame h) {
        return h.tracked() && h.confidence() >= profile.minConfidence;
    }

    private void ensureProfileLoaded(Minecraft mc) {
        UUID id = mc.getUser().getProfileId();
        if (id != null && !id.equals(profileId)) {
            profileId = id;
            onboarding = store.loadOnboarding(id);
            offerShownThisSession = false;
        }
    }

    private void onLeftWorld() {
        if (activeStage != null && onboarding != null) {
            // An interrupted stage resumes from its start next time (sanitize() also handles this on load).
            onboarding.sanitize();
            saveOnboarding();
        }
        stopStage();
        intent = MoveIntent.NONE;
        lastPos = null;
        focusSent = false;
        locomotion.stopAll();
    }

    private void saveOnboarding() {
        if (profileId != null && onboarding != null) store.saveOnboarding(profileId, onboarding);
    }

    private static void msg(Minecraft mc, String key, Object... args) {
        if (mc.player != null) mc.player.displayClientMessage(Component.translatable(key, args), false);
    }
}
