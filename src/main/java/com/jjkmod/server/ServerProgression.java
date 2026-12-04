package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.core.spin.SpinConfig;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-authoritative progression: spins, equips, pity target and cursed energy. The client only sends requests;
 * every rule is enforced here (spec section 20).
 */
public final class ServerProgression {
    private ServerProgression() {}

    public static final ProgressionService SERVICE = new ProgressionService(InnateRoster.defaults(), SpinConfig.defaults());

    /** Minimum ticks between spins per player (rate limit; the reveal animation is longer and skippable). */
    public static final int SPIN_COOLDOWN_TICKS = 4;
    /** Max horizontal speed (blocks/tick) for focused recharge to count: the player must stay still. */
    public static final double FOCUS_MAX_SPEED = 0.02;
    /** Energy HUD sync interval when values change. */
    private static final int ENERGY_SYNC_TICKS = 5;

    private static final Map<UUID, Long> lastSpinTick = new HashMap<>();
    private static final Map<UUID, Long> lastCombatTick = new HashMap<>();
    private static final Map<UUID, Boolean> focusInput = new HashMap<>();
    private static final Map<UUID, Payloads.EnergySync> lastEnergySent = new HashMap<>();

    public static void register(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener(ServerProgression::registerPayloads);
        gameBus.addListener(ServerProgression::onLogin);
        gameBus.addListener(ServerProgression::onLogout);
        gameBus.addListener(ServerProgression::onRespawn);
        gameBus.addListener(ServerProgression::onGameModeChange);
        gameBus.addListener(ServerProgression::onPlayerTick);
        gameBus.addListener(ServerProgression::onStartTracking);
        gameBus.addListener(ServerProgression::onDamage);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(Payloads.SpinRequest.TYPE, Payloads.SpinRequest.CODEC, (p, ctx) -> handle(ctx, "spin", ServerProgression::handleSpin));
        r.playToServer(Payloads.EquipRequest.TYPE, Payloads.EquipRequest.CODEC, (p, ctx) -> handle(ctx, "equip", sp -> handleEquip(sp, p.innateId())));
        r.playToServer(Payloads.TargetRequest.TYPE, Payloads.TargetRequest.CODEC, (p, ctx) -> handle(ctx, "target", sp -> handleTarget(sp, p.innateId())));
        r.playToServer(Payloads.FocusRequest.TYPE, Payloads.FocusRequest.CODEC, (p, ctx) -> handle(ctx, "focus", sp -> focusInput.put(sp.getUUID(), p.focusing())));
        r.playToServer(Payloads.CastRequest.TYPE, Payloads.CastRequest.CODEC, (p, ctx) -> handle(ctx, "cast", sp -> ServerTechniques.cast(sp, p.techniqueId())));
        r.playToServer(Payloads.TrainingRequest.TYPE, Payloads.TrainingRequest.CODEC, (p, ctx) -> handle(ctx, "training", sp -> handleTraining(sp, p)));
        r.playToServer(Payloads.TutorialPulse.TYPE, Payloads.TutorialPulse.CODEC, (p, ctx) -> handle(ctx, "pulse", ServerProgression::handlePulse));
        r.playToServer(Payloads.AbilityRequest.TYPE, Payloads.AbilityRequest.CODEC, (p, ctx) -> handle(ctx, "ability:" + p.action(), sp -> ServerAbilities.handleRequest(sp, p.action(), p.arg())));
        // Client handlers are registered separately on the client (JjkModClient) so servers never load client code.
        r.playToClient(Payloads.ProgressionSync.TYPE, Payloads.ProgressionSync.CODEC);
        r.playToClient(Payloads.SpinResult.TYPE, Payloads.SpinResult.CODEC);
        r.playToClient(Payloads.EnergySync.TYPE, Payloads.EnergySync.CODEC);
        r.playToClient(Payloads.TrainingStatus.TYPE, Payloads.TrainingStatus.CODEC);
        r.playToClient(Payloads.DivineScene.TYPE, Payloads.DivineScene.CODEC);
        r.playToClient(Payloads.FormSync.TYPE, Payloads.FormSync.CODEC);
        r.playToClient(Payloads.HardcoreShared.TYPE, Payloads.HardcoreShared.CODEC);
        r.playToClient(Payloads.VesselEvent.TYPE, Payloads.VesselEvent.CODEC);
        r.playToClient(Payloads.ChallengeStatus.TYPE, Payloads.ChallengeStatus.CODEC);
        r.playToClient(Payloads.MissionBoard.TYPE, Payloads.MissionBoard.CODEC);
    }

    private static void handleTraining(ServerPlayer sp, Payloads.TrainingRequest req) {
        switch (req.action()) {
            case "preview" -> TrainingManager.startTechnique(sp, req.techniqueId(), true);
            case "combat" -> TrainingManager.startCombat(sp);
            case "leave" -> TrainingManager.leave(sp);
            default -> { }
        }
    }

    /** Cost of the onboarding "cursed energy pulse": a harmless demo cast for tutorial stage 4 (D-033). */
    public static final double PULSE_COST = 100;
    private static final Map<UUID, Long> lastPulse = new HashMap<>();

    private static void handlePulse(ServerPlayer p) {
        long now = p.level().getGameTime();
        Long last = lastPulse.get(p.getUUID());
        if (last != null && now - last < 20) return;
        lastPulse.put(p.getUUID(), now);
        ProgressionData d = data(p);
        double max = SERVICE.maxEnergy(d, p.isCreative());
        if (!CursedEnergy.trySpend(d, PULSE_COST, max, energyMode(p))) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("jjkmod.pulse.no_energy"), true);
            return;
        }
        com.jjkmod.server.Fx.send(p.level(), net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(),
                25, 0.5, 0.5, 0.5, 0.05);
        syncEnergy(p, true);
    }

    /** Records combat for the player now (damage events call this; GameTests use it directly). */
    public static void markCombat(ServerPlayer p) {
        lastCombatTick.put(p.getUUID(), p.level().getGameTime());
    }

    /** True if the player dealt or took damage within the last {@code ticks} ticks. */
    public static boolean inCombat(ServerPlayer p, int ticks) {
        Long combat = lastCombatTick.get(p.getUUID());
        return combat != null && p.level().getGameTime() - combat < ticks;
    }

    private static void handle(IPayloadContext ctx, String kind, java.util.function.Consumer<ServerPlayer> action) {
        if (ctx.player() instanceof ServerPlayer sp) receive(sp, kind, () -> action.accept(sp));
    }

    /**
     * Every request from a client passes through here (spec 20: never trust the client, validate input rates). Dead and
     * spectating players can't act (they may still send display preferences). Each player and request kind has a token
     * bucket: a burst of {@link #REQUEST_BURST}, refilling {@link #REQUEST_PER_SECOND} a second, far above human pace.
     * Excess requests are dropped and logged (at most once a minute). Each request's own handler still validates
     * ownership, mode, cost and cooldown. Returns whether the request was run.
     */
    public static boolean receive(ServerPlayer sp, String kind, Runnable action) {
        if (!mayAct(sp, kind)) return false;
        if (!LIMITER.allow(sp.getUUID() + ":" + kind, sp.level().getGameTime())) {
            long now = System.currentTimeMillis();
            if (now - lastRateLog > 60_000) {
                lastRateLog = now;
                JjkMod.LOGGER.warn("Dropping requests over the rate limit ({} so far, latest: {} from {})",
                        LIMITER.takeDropped(), kind, sp.getGameProfile().name());
            }
            return false;
        }
        action.run();
        return true;
    }

    /** Preferences are always accepted; gameplay requests only from living, non-spectating players. */
    public static boolean mayAct(ServerPlayer sp, String kind) {
        if ("ability:fx_prefs".equals(kind)) return true;
        return sp.isAlive() && !sp.isSpectator();
    }

    public static final int REQUEST_BURST = 20;
    public static final int REQUEST_PER_SECOND = 10;
    static final com.jjkmod.core.net.RequestLimiter LIMITER = new com.jjkmod.core.net.RequestLimiter(REQUEST_BURST, REQUEST_PER_SECOND);
    private static long lastRateLog;

    // ------------------------------------------------------------------ public API (also used by commands/tests)

    public static ProgressionData data(ServerPlayer p) {
        return p.getData(ModAttachments.PROGRESSION);
    }

    /** Spin with an explicit mode and random source (GameTests use a seeded source). Does not send packets. */
    public static ProgressionService.SpinOutcome spin(ServerPlayer p, boolean creative, Rng rng) {
        ProgressionData d = data(p);
        boolean hadInnate = d.equipped != null;
        ProgressionService.SpinOutcome out = SERVICE.spin(d, creative, rng);
        if (!creative && out != null && out.roll() != null) {
            // Advancements: a Special Grade by luck alone, or one delivered by the pity guarantee.
            if (out.roll().hardPity()) ServerAdvancements.fire(p, "patience_pays_off");
            else if (out.roll().grade() == com.jjkmod.core.innate.Grade.SPECIAL && !out.roll().targetBoost()) ServerAdvancements.fire(p, "getting_lucky");
        }
        if (!hadInnate && d.equipped != null && !creative) {
            // First innate ever: start with a full reserve.
            d.energy = SERVICE.maxEnergy(d, false);
        }
        return out;
    }

    public static void sync(ServerPlayer p) {
        ServerAdvancements.checkState(p);
        send(p, new Payloads.ProgressionSync(ProgressionJson.toJson(data(p)), p.isCreative()));
        lastEnergySent.remove(p.getUUID());
        syncEnergy(p, true);
    }

    public static CursedEnergy.Mode energyMode(ServerPlayer p) {
        if (p.isCreative()) return CursedEnergy.Mode.CREATIVE;
        return p.level().getLevelData().isHardcore() ? CursedEnergy.Mode.HARDCORE : CursedEnergy.Mode.SURVIVAL;
    }

    // ------------------------------------------------------------------ request handlers

    private static void handleSpin(ServerPlayer p) {
        long now = p.level().getGameTime();
        Long last = lastSpinTick.get(p.getUUID());
        if (last != null && now - last < SPIN_COOLDOWN_TICKS) return; // too fast: ignore silently
        lastSpinTick.put(p.getUUID(), now);

        boolean creative = p.isCreative();
        ProgressionService.SpinOutcome out = spin(p, creative, Rng.secure());
        if (!creative) {
            JjkMod.LOGGER.debug("{} spun {} (new={}, pity {} -> {})", p.getGameProfile().name(),
                    out.innate().id(), out.isNew(), out.pityBefore(), out.pityAfter());
        }
        send(p, new Payloads.SpinResult(out.innate().id(), out.isNew(), creative,
                out.pityAfter(), out.roll().hardPity()));
        sync(p);
    }

    private static void handleEquip(ServerPlayer p, String id) {
        ProgressionService.EquipResult r = SERVICE.equip(data(p), id, p.isCreative());
        if (r != ProgressionService.EquipResult.OK) {
            JjkMod.LOGGER.debug("Rejected equip of {} by {}: {}", id, p.getGameProfile().name(), r);
        }
        sync(p);
    }

    private static void handleTarget(ServerPlayer p, String id) {
        SERVICE.setTarget(data(p), id == null || id.isEmpty() ? null : id);
        sync(p);
    }

    // ------------------------------------------------------------------ events

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            if (!p.isCreative()) SERVICE.onLeaveCreative(data(p)); // never resume in a stale creative test equip
            sync(p);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        lastSpinTick.remove(id);
        LIMITER.forget(id + ":");
        lastCombatTick.remove(id);
        focusInput.remove(id);
        lastEnergySent.remove(id);
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            // Death drains the reserve; respawn with full energy like vanilla health (proposed, D-024).
            ProgressionData d = data(p);
            d.energy = SERVICE.maxEnergy(d, p.isCreative());
            sync(p);
        }
    }

    private static void onGameModeChange(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        boolean wasCreative = e.getCurrentGameMode() == GameType.CREATIVE;
        boolean nowCreative = e.getNewGameMode() == GameType.CREATIVE;
        if (wasCreative && !nowCreative) {
            ProgressionService.LeaveResult r = SERVICE.onLeaveCreative(data(p));
            // Spec 9: the token appears with closed eyes: "So you do not choose me."
            if (r.divineRevoked()) {
                send(p, new Payloads.DivineScene("reject"));
                ServerVoice.play(p, "divine_reject");
            }
        }
        // Sync after the change has been applied (stats depend on the new mode too).
        p.level().getServer().execute(() -> {
            sync(p);
            ServerAbilities.applyStats(p, true);
        });
    }

    private static void onDamage(LivingDamageEvent.Post e) {
        if (e.getNewDamage() <= 0) return;
        long now = e.getEntity().level().getGameTime();
        if (e.getEntity() instanceof ServerPlayer victim) lastCombatTick.put(victim.getUUID(), now);
        Entity attacker = e.getSource().getEntity();
        if (attacker instanceof ServerPlayer sp) lastCombatTick.put(sp.getUUID(), now);
    }

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        ProgressionData d = data(p);
        updateVisibleForm(p, d);
        CursedEnergy.Mode mode = energyMode(p);
        double max = SERVICE.maxEnergy(d, p.isCreative());
        long now = p.level().getGameTime();
        Long combat = lastCombatTick.get(p.getUUID());
        boolean inCombat = combat != null && now - combat < CursedEnergy.COMBAT_TICKS;
        // Heavenly Restriction: zero cursed energy. Stored energy is kept (not drained, not regenerated) for switching back.
        if (!d.restricted) CursedEnergy.tick(d, max, mode, isFocusing(p), inCombat);
        if (now % ENERGY_SYNC_TICKS == 0) syncEnergy(p, false);
    }

    /** Focused recharge needs the input AND the player standing still (spec: "remain still"). */
    public static boolean isFocusing(ServerPlayer p) {
        if (!focusInput.getOrDefault(p.getUUID(), false)) return false;
        var v = p.getDeltaMovement();
        return Math.sqrt(v.x * v.x + v.z * v.z) <= FOCUS_MAX_SPEED;
    }

    private static void syncEnergy(ServerPlayer p, boolean force) {
        ProgressionData d = data(p);
        boolean creative = p.isCreative();
        // Heavenly Restriction hides the bar (max 0); the stored energy stays untouched.
        Payloads.EnergySync msg = d.restricted ? new Payloads.EnergySync(0f, 0f, false, false)
                : new Payloads.EnergySync((float) d.energy, (float) SERVICE.maxEnergy(d, creative), creative, isFocusing(p));
        Payloads.EnergySync prev = lastEnergySent.get(p.getUUID());
        if (!force && msg.equals(prev)) return;
        lastEnergySent.put(p.getUUID(), msg);
        send(p, msg);
    }

    /**
     * Sends only if the client negotiated this mod's channel. Clients without the mod (or GameTest fake players)
     * simply don't receive UI updates; server-side state is unaffected.
     */
    /** Radius within which form changes are sent; beyond it, start-tracking sends the form when the player comes into view. */
    static final double FORM_BROADCAST_RADIUS = 160;

    /** Broadcasts a form change so every nearby client can draw the form's model. Returns true if it changed. */
    public static boolean updateVisibleForm(ServerPlayer p, ProgressionData d) {
        String visible = d.form == null ? "" : d.form;
        if (visible.equals(p.getData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM))) return false;
        p.setData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM, visible);
        broadcastForm(p);
        ServerAdvancements.award(p, com.jjkmod.core.advancement.AdvancementRules.forForm(visible));
        if ("heian".equals(visible)) ServerVoice.play(p, "heian");
        if ("god".equals(visible)) ServerVoice.play(p, "full_god");
        return true;
    }

    static void broadcastForm(ServerPlayer p) {
        var msg = new Payloads.FormSync(p.getId(), p.getData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM));
        for (ServerPlayer other : p.level().players()) {
            if (other == p || other.distanceToSqr(p) < FORM_BROADCAST_RADIUS * FORM_BROADCAST_RADIUS) send(other, msg);
        }
    }

    private static void onStartTracking(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer target) {
            String form = target.getData(com.jjkmod.registry.ModAttachments.VISIBLE_FORM);
            if (!form.isEmpty()) send(viewer, new Payloads.FormSync(target.getId(), form));
        }
    }

    private static void send(ServerPlayer p, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        PacketHelper.send(p, payload);
    }
}