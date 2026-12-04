package com.jjkmod.client;

import com.jjkmod.JjkMod;
import com.jjkmod.JjkModClient;
import com.jjkmod.client.screen.CalibrationScreen;
import com.jjkmod.client.screen.CollectionScreen;
import com.jjkmod.client.screen.JujutsuMenuScreen;
import com.jjkmod.client.screen.TechniquesScreen;
import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.core.tutorial.TaskList;
import com.jjkmod.network.Payloads;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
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
    private final GestureRegistry registry = GestureRegistry.full();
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

    private TaskList stageTasks;
    private float lastEnergy = -1;
    private int focusTicks;
    private final java.util.Set<String> viewedEntries = new java.util.HashSet<>();
    private long combatSessionsSeen;
    private String selectedTechnique;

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
    public String lastTriggered() { return tick - lastTriggeredTick < 60 ? lastTriggered : null; }

    private String lastTriggered;
    private long lastTriggeredTick = -1000;
    private boolean calibrationHintShown;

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
            List<GestureEvent> events = recognizer.update(frame, enabledCategories());
            // Forming a technique sign suspends gesture locomotion (spec 2).
            locomotion.setSuspended(recognizer.anyInProgress("technique"));
            intent = locomotion.update(frame, events, recognizer.trackingLostThisTick());
            interactKeys(mc, events);
            for (GestureEvent e : events) {
                if (e.kind() != GestureEvent.Kind.TRIGGERED) continue;
                if (e.is("jjkmod:emergency_menu")) openMenu(mc);
                if (e.is("jjkmod:restriction_switch")) ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest("restriction", ""));
                if (e.is("jjkmod:finger_extraction")) ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest("extract", ""));
                TechniqueRoster.defaults().byGesture(e.gesture().id()).ifPresent(t -> {
                    ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest("sign", t.id())); // "Natural Talent"
                    castTechnique(t.id());
                });
                if (com.jjkmod.core.ability.AbilityRoster.defaults().get(e.gesture().id()).isPresent()) {
                    ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest("sign", e.gesture().id()));
                    castTechnique(e.gesture().id());
                }
            }
            if (intent.turnDegrees() != 0) player.setYRot(player.getYRot() + (float) intent.turnDegrees());
        } else if (mode.usesGestures() && frame != null && mc.screen != null) {
            releaseInteractKeys(mc);
            // A screen is open (inventory, menus): only the system signs are live, so hand-tracking players can close
            // screens without a controller. The menu sign (open hand in front of the mouth) closes any screen that
            // Escape could close. The re-arm rule means the hold that opened a menu never closes it straight away.
            if (intent != MoveIntent.NONE) locomotion.stopAll();
            intent = MoveIntent.NONE;
            for (GestureEvent e : recognizer.update(frame, java.util.Set.of("system"))) {
                if (e.kind() == GestureEvent.Kind.TRIGGERED && e.is("jjkmod:emergency_menu") && mc.screen != null
                        && mc.screen.shouldCloseOnEsc()) {
                    mc.screen.onClose();
                }
            }
        } else {
            releaseInteractKeys(mc);
            if (intent != MoveIntent.NONE) {
                recognizer.reset(frame);
                locomotion.stopAll();
            }
            intent = MoveIntent.NONE;
        }

        while (JjkModClient.MENU_KEY.consumeClick()) openMenu(mc);
        while (JjkModClient.COLLECTION_KEY.consumeClick()) mc.setScreen(new CollectionScreen(null));
        while (JjkModClient.CAST_KEY.consumeClick()) onCastKey(mc);

        // Focused recharge: both-palms gesture (hand tracking) or held key. Sent only on change; server verifies stillness.
        boolean focusing = mc.screen == null && (mode.usesGestures()
                ? recognizer.isActive("jjkmod:focused_recharge")
                : JjkModClient.FOCUS_KEY.isDown());
        if (focusing != focusSent) {
            focusSent = focusing;
            ClientProgression.sendFocus(focusing);
        }

        GestureDebug.tick(this, frame);
        // First time real hand tracking appears and the hands were never calibrated: offer calibration once.
        if (caps.fingerTracking() && !calibrationHintShown && !profile.calibrated) {
            calibrationHintShown = true;
            player.displayClientMessage(Component.translatable("jjkmod.input.calibrate_hint"), false);
        }

        tickTutorial(mc, player, frame);

        if (spinnerOnJoin && ClientProgression.synced() && mc.screen == null && player.tickCount > 20) {
            spinnerOnJoin = false;
            ClientProgression.openSpinner(mc);
        } else if (onboarding != null && !onboarding.offered && !offerShownThisSession && mc.screen == null
                && player.tickCount > 40) {
            offerShownThisSession = true;
            mc.setScreen(new OnboardingOfferScreen());
        } else if (player.tickCount > 60 && onboarding != null && onboarding.offered) {
            maybeOfferInnateTutorial(mc);
        }
    }

    /** Title-screen spinner shortcut: open the spinner as soon as the chosen world is joined and synced. */
    public void openSpinnerOnNextJoin() {
        spinnerOnJoin = true;
    }

    /** Applies gesture locomotion to the vanilla input. Only in hand-tracking mode, so desktop/VR controls are untouched. */
    public void applyMovement(ClientInput input) {
        // Only take over while a movement gesture is active; otherwise leave thumbstick/keyboard movement alone
        // (capacitive controllers can report finger data while the player is also using the stick).
        if (selector.current() != InputMode.HAND_TRACKING || intent.isIdle()) return;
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
        } else if (activeStage == TutorialStage.EMERGENCY_CONTROLS && stageTasks != null) {
            if (mc.screen instanceof JujutsuMenuScreen) stageTasks.complete("open_menu");
            else if (stageTasks.isDone("open_menu") && mc.screen == null) stageTasks.complete("close_menu");
            if (stageTasks.isComplete()) completeStage(mc, TutorialStage.EMERGENCY_CONTROLS);
        } else if (activeStage == TutorialStage.CURSED_ENERGY && stageTasks != null) {
            if (ClientProgression.equipped().isPresent()) stageTasks.complete("have_innate");
            var e = ClientProgression.energy();
            if (lastEnergy >= 0 && e.energy() < lastEnergy - 50) stageTasks.complete("spend");
            lastEnergy = e.energy();
            if (stageTasks.isDone("spend") && e.focused() && ++focusTicks >= 40) stageTasks.complete("recharge");
            if (stageTasks.isComplete()) completeStage(mc, TutorialStage.CURSED_ENERGY);
        } else if (activeStage == TutorialStage.HAND_SIGNS && stageTasks != null) {
            if (viewedEntries.size() >= 3) stageTasks.complete("view_three");
            if (stageTasks.isComplete() && mc.screen == null) completeStage(mc, TutorialStage.HAND_SIGNS);
        } else if (activeStage == TutorialStage.COMBAT && stageTasks != null) {
            if (ClientTraining.active() && "COMBAT".equals(ClientTraining.str("kind"))) stageTasks.complete("enter_drill");
            if (ClientTraining.sessionCounter() != combatSessionsSeen) {
                combatSessionsSeen = ClientTraining.sessionCounter();
                if (ClientTraining.lastCombatCompleted()) stageTasks.complete("finish_drill");
            }
            if (stageTasks.isComplete()) completeStage(mc, TutorialStage.COMBAT);
        }
    }

    // ------------------------------------------------------------------ techniques

    /** Same server pipeline for gesture, menu and V key (spec 2: identical validation for all routes). */
    public void castTechnique(String id) {
        if (com.jjkmod.core.ability.AbilityRoster.defaults().get(id).isPresent()) {
            ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest("cast", id));
        } else {
            ClientPacketDistributor.sendToServer(new Payloads.CastRequest(id));
        }
    }

    private final com.jjkmod.core.ability.AbilityService abilities = new com.jjkmod.core.ability.AbilityService(
            com.jjkmod.core.ability.AbilityRoster.defaults(), com.jjkmod.core.ability.Forms.defaults(),
            com.jjkmod.core.innate.InnateRoster.defaults());
    private final java.util.Set<String> innateOffersThisSession = new java.util.HashSet<>();

    private boolean useHeld, attackHeld;

    /**
     * Hand-tracking use/attack (D-079): a pinch (dominant hand) presses Minecraft's use key, a fist held out in front
     * presses attack. A tap registers on start; holding keeps the key down (eating, drawing a bow, mining).
     */
    private void interactKeys(Minecraft mc, List<GestureEvent> events) {
        for (GestureEvent e : events) {
            boolean use = e.is("jjkmod:use_item"), attack = e.is("jjkmod:attack");
            if (!use && !attack) continue;
            net.minecraft.client.KeyMapping key = use ? mc.options.keyUse : mc.options.keyAttack;
            switch (e.kind()) {
                case STARTED -> {
                    net.minecraft.client.KeyMapping.click(key.getKey());
                    key.setDown(true);
                    if (use) useHeld = true; else attackHeld = true;
                    lastTriggered = e.gesture().name();
                    lastTriggeredTick = tick;
                }
                case ENDED, CANCELLED_TRACKING_LOST -> {
                    key.setDown(false);
                    if (use) useHeld = false; else attackHeld = false;
                }
                default -> { }
            }
        }
    }

    private void releaseInteractKeys(Minecraft mc) {
        if (useHeld) mc.options.keyUse.setDown(false);
        if (attackHeld) mc.options.keyAttack.setDown(false);
        useHeld = attackHeld = false;
    }

    /** Always-on gesture categories plus the active innate's signs (only one innate's signs are live at a time). */
    private java.util.Set<String> enabledCategories() {
        java.util.Set<String> s = new java.util.HashSet<>(java.util.List.of("movement", "system", "energy", "technique", "trait", "interact"));
        String active = abilities.activeInnate(ClientProgression.data(), ClientProgression.creative());
        if (active != null) s.add(com.jjkmod.core.ability.AbilityRoster.category(active));
        java.util.Map<String, com.jjkmod.core.input.HandRole> binding = new java.util.HashMap<>();
        if (abilities.godEquipped(ClientProgression.data(), ClientProgression.creative())) {
            // God's own signs (Throne of Eternity, Full God) stay live alongside the channelled innates.
            s.add(com.jjkmod.core.ability.AbilityRoster.category(com.jjkmod.core.ability.AbilityService.GOD));
            // Two channels: an innate in each hand. The dominant hand makes the first innate's one-handed signs (and
            // all two-handed ones); the off hand makes the second innate's one-handed signs.
            String off = ClientProgression.data().godChannelOff;
            if (active != null && off != null && !off.equals(active)) {
                String offCat = com.jjkmod.core.ability.AbilityRoster.category(off);
                s.add(offCat);
                binding.put(com.jjkmod.core.ability.AbilityRoster.category(active), com.jjkmod.core.input.HandRole.MAIN);
                binding.put(offCat, com.jjkmod.core.input.HandRole.OFF);
            }
        }
        recognizer.setCategoryHands(binding);
        return s;
    }

    public void markInnateTutorialOffered(String innate) {
        if (onboarding == null || innate == null) return;
        onboarding.innateTutorialsOffered.add(innate);
        saveOnboarding();
    }

    /** Spec 2.1: offer a tailored tutorial the first time an innate is equipped. */
    private void maybeOfferInnateTutorial(Minecraft mc) {
        if (onboarding == null || mc.screen != null || activeStage != null || ClientTraining.active() || !ClientProgression.synced()) return;
        String innate = abilities.activeInnate(ClientProgression.data(), ClientProgression.creative());
        if (innate == null || onboarding.innateTutorialsOffered.contains(innate) || !innateOffersThisSession.add(innate)) return;
        if (com.jjkmod.core.ability.AbilityRoster.defaults().forInnate(innate).isEmpty()) return;
        String name = com.jjkmod.core.innate.InnateRoster.defaults().get(innate).map(i -> i.name()).orElse(innate);
        mc.setScreen(new com.jjkmod.client.screen.InnateTutorialOfferScreen(innate, name));
    }

    public String selectedTechnique() { return selectedTechnique; }

    public void selectTechnique(String id) { selectedTechnique = id; }

    private void onCastKey(Minecraft mc) {
        if (activeStage == TutorialStage.CURSED_ENERGY && stageTasks != null && !stageTasks.isDone("spend")) {
            ClientPacketDistributor.sendToServer(new Payloads.TutorialPulse());
            return;
        }
        if (selectedTechnique == null) {
            mc.setScreen(new TechniquesScreen(null)); // nothing selected yet: let the player pick
        } else {
            castTechnique(selectedTechnique);
        }
    }

    public InputFrame lastFrame() { return lastFrame; }
    public long tick() { return tick; }
    public GestureRecognizer recognizer() { return recognizer; }

    public void onGuideOpened() {
        if (activeStage == TutorialStage.HAND_SIGNS && stageTasks != null) stageTasks.complete("open_guide");
    }

    public void onGuideEntryViewed(String techniqueId) {
        viewedEntries.add(techniqueId);
    }

    /** Task keys and completion for the HUD (stages 3-6). */
    public TaskList stageTasks() { return stageTasks; }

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
            case EMERGENCY_CONTROLS -> {
                stageTasks = new TaskList("open_menu", "close_menu");
                mc.setScreen(null);
            }
            case CURSED_ENERGY -> {
                stageTasks = new TaskList("have_innate", "spend", "recharge");
                lastEnergy = -1;
                focusTicks = 0;
                mc.setScreen(null);
            }
            case HAND_SIGNS -> {
                stageTasks = new TaskList("open_guide", "view_three");
                viewedEntries.clear();
                mc.setScreen(null);
            }
            case COMBAT -> {
                // Safe drill in a private training ground against harmless dummies.
                stageTasks = new TaskList("enter_drill", "finish_drill");
                combatSessionsSeen = ClientTraining.sessionCounter();
                mc.setScreen(null);
                ClientTraining.requestCombat();
            }
            default -> stopStage();
        }
    }

    /** Retry entering the combat drill (e.g. after being refused for being in combat). */
    public void retryCombatDrill() {
        if (activeStage == TutorialStage.COMBAT && !ClientTraining.active()) ClientTraining.requestCombat();
    }

    /** Jujutsu Menu > Skip this step: calibration can never trap the player. */
    public void skipCalibrationStep() {
        if (activeStage == TutorialStage.CALIBRATION && calibration != null) calibration.skipStep();
    }

    private void finishCalibration(Minecraft mc) {
        for (String w : calibration.warnings()) {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal(w), false);
        }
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
        stageTasks = null;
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

    /** Arm length (menu): Short / Medium / Long, or whatever calibration measured. Saved with the profile. */
    public void cycleArmLength() {
        double r = profile.reach;
        profile.reach = r < 0.55 ? CalibrationProfile.REACH_MEDIUM : r < 0.72 ? CalibrationProfile.REACH_LONG : CalibrationProfile.REACH_SHORT;
        store.saveCalibration(profile);
        recognizer.reset(lastFrame);
    }

    /** Dominant hand is a setting (calibration no longer asks): it decides which hand walks and which turns. */
    public void toggleDominantHand() {
        profile.dominantHand = profile.dominantHand.opposite();
        store.saveCalibration(profile);
        recognizer.reset(lastFrame);
        locomotion.stopAll();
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
