package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueService;
import com.jjkmod.core.training.ReturnSnapshot;
import com.jjkmod.core.training.ShrineDrill;
import com.jjkmod.core.training.TrainingSession;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Private, safe training grounds (spec 2.1 and 12) in the {@code jjkmod:training} dimension.
 *
 * <p>Safety rules, all enforced here: no damage of any kind in the dimension (so even Hardcore players can't die);
 * no block breaking/placing or item dropping; no entry during combat (can't escape a fight) and cooldowns are untouched
 * (can't reset them); no game-mode changes; the player's exact location, health, food and effects are restored on
 * return, including after a disconnect or crash. Only a legitimate scroll completion teaches a technique, at most
 * once (no farming).
 */
public final class TrainingManager {
    private TrainingManager() {}

    public static final ResourceKey<Level> TRAINING = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(JjkMod.MODID, "training"));
    /** Cannot start training within this many ticks of combat (10 s). */
    public static final int COMBAT_LOCK_TICKS = 200;
    /** Plots are spaced far apart so sessions are private. */
    private static final int PLOT_SPACING = 512;
    private static final int PLOT_ORIGIN_X = 100_000;
    /** Surface of the flat floor (bedrock -64, smooth stone -63/-62). */
    private static final double FLOOR_Y = -61;
    /** Ticks to wait after completion before returning the player. */
    private static final int RETURN_DELAY = 60;
    private static final String DUMMY_TAG = "jjkmod_training_dummy";
    private static final String HIDDEN_TAG = "jjkmod_hidden_target";

    private static final class Active {
        final TrainingSession session;
        final int slot;
        final Vec3 center;
        final List<Entity> entities = new ArrayList<>();
        ShrineDrill shrine;
        long completedAt = -1;
        long defendStrikeAt = -1;
        boolean detectedThisCast;

        Active(TrainingSession session, int slot, Vec3 center) {
            this.session = session;
            this.slot = slot;
            this.center = center;
        }
    }

    private static final Map<UUID, Active> sessions = new HashMap<>();
    private static final Set<Integer> freeSlots = new TreeSet<>();
    private static int nextSlot = 0;

    public static void register(IEventBus gameBus) {
        gameBus.addListener(TrainingManager::onServerTick);
        gameBus.addListener(TrainingManager::onIncomingDamage);
        gameBus.addListener(TrainingManager::onAttack);
        gameBus.addListener(TrainingManager::onBreak);
        gameBus.addListener(TrainingManager::onPlace);
        gameBus.addListener(TrainingManager::onToss);
        gameBus.addListener(TrainingManager::onLogin);
        gameBus.addListener(TrainingManager::onLogout);
        gameBus.addListener(TrainingManager::onRespawn);
    }

    public static boolean inSession(ServerPlayer p) {
        return sessions.containsKey(p.getUUID());
    }

    /** The dimension used for training. Only GameTests change it (their world has no datapack dimensions). */
    private static ResourceKey<Level> trainingKey = TRAINING;

    /** GameTest hook: use another existing dimension as the training ground; pass null to restore. */
    public static void useDimensionForTests(ResourceKey<Level> key) {
        trainingKey = key == null ? TRAINING : key;
    }

    public static boolean inTrainingDimension(Entity e) {
        return e.level().dimension() == trainingKey;
    }

    public static boolean isHiddenTarget(Entity e) {
        return e.getTags().contains(HIDDEN_TAG);
    }

    // ------------------------------------------------------------------ starting

    public enum StartResult { OK, ALREADY_TRAINING, IN_COMBAT, UNAVAILABLE, NO_DIMENSION, BUSY }

    /**
     * @param preview Hand Sign Guide practice: works for locked techniques and never grants anything
     */
    public static StartResult startTechnique(ServerPlayer p, String techniqueId, boolean preview) {
        Technique t = ServerTechniques.SERVICE.roster().get(techniqueId).orElse(null);
        if (t == null || !t.available()) return reply(p, StartResult.UNAVAILABLE);
        return start(p, TrainingSession.technique(techniqueId, t.practice(), t.objective(), preview));
    }

    /** Tailored tutorial for the player's active innate (spec 2.1): try each ability on harmless dummies. */
    public static StartResult startInnate(ServerPlayer p, String innateId) {
        if (innateId == null) return reply(p, StartResult.UNAVAILABLE);
        var abilities = ServerAbilities.SERVICE.roster().forInnate(innateId).stream()
                .filter(a -> a.minFingers() <= ServerAbilities.SERVICE.fingers(ServerProgression.data(p), p.isCreative()))
                .map(com.jjkmod.core.ability.Ability::id).toList();
        if (abilities.isEmpty()) return reply(p, StartResult.UNAVAILABLE);
        return start(p, TrainingSession.innate(innateId, abilities));
    }

    /** An innate ability was cast; counts toward an innate tutorial. */
    public static void onAbilityCast(ServerPlayer p, String abilityId) {
        Active a = sessions.get(p.getUUID());
        if (a == null) return;
        a.session.onAbility(abilityId);
        sendStatus(p, a, null);
    }

    /** Onboarding stage 6 combat drill (never grants anything). */
    public static StartResult startCombat(ServerPlayer p) {
        return start(p, TrainingSession.combat());
    }

    private static StartResult start(ServerPlayer p, TrainingSession session) {
        if (inSession(p) || inTrainingDimension(p)) return reply(p, StartResult.ALREADY_TRAINING);
        if (ServerProgression.inCombat(p, COMBAT_LOCK_TICKS)) return reply(p, StartResult.IN_COMBAT);
        if (p.isPassenger() || p.isSleeping() || !p.isAlive()) return reply(p, StartResult.BUSY);
        ServerLevel training = p.level().getServer().getLevel(trainingKey);
        if (training == null) return reply(p, StartResult.NO_DIMENSION);

        ReturnSnapshot snap = snapshot(p);
        p.setData(ModAttachments.TRAINING_RETURN, snap.toJson());

        int slot = freeSlots.isEmpty() ? nextSlot++ : popSlot();
        Vec3 center = new Vec3(PLOT_ORIGIN_X + slot * PLOT_SPACING + 0.5, FLOOR_Y, 0.5);
        Active a = new Active(session, slot, center);
        sessions.put(p.getUUID(), a);
        p.teleport(new TeleportTransition(training, center, Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING));
        p.resetFallDistance();
        setupScenario(p, training, a);
        p.displayClientMessage(Component.translatable("jjkmod.training.entered"), false);
        sendStatus(p, a, null);
        return StartResult.OK;
    }

    private static int popSlot() {
        int s = freeSlots.iterator().next();
        freeSlots.remove(s);
        return s;
    }

    private static StartResult reply(ServerPlayer p, StartResult r) {
        if (r != StartResult.OK) {
            p.displayClientMessage(Component.translatable("jjkmod.training.start_" + r.name().toLowerCase()), true);
        }
        return r;
    }

    private static void setupScenario(ServerPlayer p, ServerLevel level, Active a) {
        TrainingSession s = a.session;
        Vec3 c = a.center;
        long now = ServerTechniques.now(p);
        if (s.kind() == TrainingSession.Kind.COMBAT) {
            spawnDummy(level, a, c.add(0, 0, 3), false);
            a.defendStrikeAt = now + 100;
            return;
        }
        if (s.kind() == TrainingSession.Kind.INNATE) {
            spawnDummy(level, a, c.add(0, 0, 4), false);
            spawnDummy(level, a, c.add(3, 0, 6), false);
            return;
        }
        switch (s.objective()) {
            case "heal_to_full" -> p.setHealth(Math.max(1f, p.getMaxHealth() / 2f)); // safe: restored on return
            case "survive_shrine" -> a.shrine = new ShrineDrill(now);
            case "black_flash_hit" -> spawnDummy(level, a, c.add(0, 0, 2.5), false);
            case "detect_hidden" -> {
                spawnDummy(level, a, c.add(7, 0, 4), true);
                spawnDummy(level, a, c.add(-6, 0, 7), true);
                spawnDummy(level, a, c.add(2, 0, -8), true);
            }
            default -> { }
        }
    }

    private static void spawnDummy(ServerLevel level, Active a, Vec3 pos, boolean hidden) {
        Zombie z = EntityType.ZOMBIE.create(level, EntitySpawnReason.EVENT);
        if (z == null) return;
        z.snapTo(pos.x, pos.y, pos.z, 180f, 0f);
        z.setNoAi(true);
        z.setSilent(true);
        z.setPersistenceRequired();
        z.setCustomName(Component.translatable(hidden ? "jjkmod.training.hidden_curse" : "jjkmod.training.dummy"));
        z.setCustomNameVisible(!hidden);
        z.addTag(DUMMY_TAG);
        if (hidden) {
            z.addTag(HIDDEN_TAG);
            z.setInvisible(true);
        }
        level.addFreshEntity(z);
        a.entities.add(z);
    }

    // ------------------------------------------------------------------ events from techniques

    public static void onCast(ServerPlayer p, String techniqueId) {
        Active a = sessions.get(p.getUUID());
        if (a == null) return;
        a.detectedThisCast = false;
        a.session.onCast(techniqueId);
        sendStatus(p, a, null);
    }

    public static void onBlackFlash(ServerPlayer p, Entity target) {
        Active a = sessions.get(p.getUUID());
        if (a == null || !target.getTags().contains(DUMMY_TAG)) return;
        if ("black_flash_hit".equals(a.session.objective())) {
            a.session.objectiveMet();
            sendStatus(p, a, null);
        }
    }

    public static void onCurseDetected(ServerPlayer p, Entity target) {
        Active a = sessions.get(p.getUUID());
        if (a == null || !isHiddenTarget(target) || a.detectedThisCast) return;
        if ("detect_hidden".equals(a.session.objective()) && a.session.phase() == TrainingSession.Phase.OBJECTIVE) {
            a.detectedThisCast = true;
            a.session.objectiveMet();
            sendStatus(p, a, null);
        }
    }

    // ------------------------------------------------------------------ ticking

    /**
     * Sessions are advanced by the server tick (not the player's own tick), so completion and the automatic return
     * happen reliably for every kind of player connection.
     */
    private static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        if (sessions.isEmpty()) return;
        for (UUID id : new ArrayList<>(sessions.keySet())) {
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(id);
            Active a = sessions.get(id);
            if (p != null && a != null) tickSession(p, a);
        }
    }

    private static void tickSession(ServerPlayer p, Active a) {
        if (!inTrainingDimension(p)) {
            // Moved out by other means (e.g. an operator): end cleanly without teleporting.
            finish(p, a, false);
            return;
        }
        long now = ServerTechniques.now(p);
        TrainingSession s = a.session;

        if (!s.complete()) {
            if ("heal_to_full".equals(s.objective()) && s.phase() == TrainingSession.Phase.OBJECTIVE
                    && p.getHealth() >= p.getMaxHealth()) {
                s.objectiveMet();
                sendStatus(p, a, null);
            }
            if (a.shrine != null && s.phase() == TrainingSession.Phase.OBJECTIVE) tickShrine(p, a, now);
            if (s.kind() == TrainingSession.Kind.COMBAT) tickCombat(p, a, now);
        }

        if (s.complete() && a.completedAt < 0) {
            a.completedAt = now;
            onComplete(p, a);
        }
        if (a.completedAt >= 0 && now - a.completedAt >= RETURN_DELAY) finish(p, a, true);
    }

    private static void tickShrine(ServerPlayer p, Active a, long now) {
        ShrineDrill.Event ev = a.shrine.tick(now, ServerTechniques.isSimpleDomainActive(p));
        ServerLevel level = p.level();
        switch (ev) {
            case WARNING -> {
                p.displayClientMessage(Component.translatable("jjkmod.training.shrine_warning"), true);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.4f, 0.6f);
                ring(level, a.center, 6, ParticleTypes.CRIMSON_SPORE);
            }
            case BLOCKED -> {
                ring(level, a.center, 3, ParticleTypes.SWEEP_ATTACK);
                a.session.objectiveMet();
                sendStatus(p, a, new Msg("jjkmod.training.shrine_blocked"));
            }
            case HIT -> {
                ring(level, a.center, 2, ParticleTypes.SWEEP_ATTACK);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1f, 0.5f);
                a.session.fail(); // no damage: training is safe; the exercise just restarts
                sendStatus(p, a, new Msg("jjkmod.training.shrine_hit"));
            }
            case NONE -> {
                long t = a.shrine.ticksToSlash(now);
                if (t > 0 && t % 10 == 0) ring(level, a.center, 6, ParticleTypes.CRIMSON_SPORE);
            }
        }
    }

    private static void tickCombat(ServerPlayer p, Active a, long now) {
        if (a.defendStrikeAt < 0) return;
        long t = a.defendStrikeAt - now;
        Entity dummy = a.entities.isEmpty() ? null : a.entities.get(0);
        if (dummy == null) return;
        if (t == 30) {
            p.displayClientMessage(Component.translatable("jjkmod.training.defend_warning"), true);
            p.level().playSound(null, dummy.getX(), dummy.getY(), dummy.getZ(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 0.6f, 1f);
        }
        if (t > 0 && t <= 30 && t % 5 == 0) {
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.ANGRY_VILLAGER, dummy.getX(), dummy.getY() + 2.2, dummy.getZ(), 1, 0.2, 0.1, 0.2, 0);
        }
        if (t <= 0) {
            // Defended: crouching/guarding, raising a shield, or stepping out of reach. Never any real damage.
            boolean defended = p.isCrouching() || p.isBlocking() || p.distanceTo(dummy) > 4.0;
            if (defended) a.session.onDefended();
            sendStatus(p, a, new Msg(defended ? "jjkmod.training.defended" : "jjkmod.training.not_defended"));
            a.defendStrikeAt = now + 100;
        }
    }

    private static void ring(ServerLevel level, Vec3 c, double r, net.minecraft.core.particles.SimpleParticleType type) {
        for (int i = 0; i < 32; i++) {
            double ang = i * Math.PI * 2 / 32;
            com.jjkmod.server.Fx.send(level, type, c.x + Math.cos(ang) * r, c.y + 1.0, c.z + Math.sin(ang) * r, 1, 0, 0.2, 0, 0);
        }
    }

    // ------------------------------------------------------------------ completion and return

    private static void onComplete(ServerPlayer p, Active a) {
        TrainingSession s = a.session;
        Msg msg;
        if (s.kind() == TrainingSession.Kind.COMBAT) {
            msg = new Msg("jjkmod.training.combat_done");
        } else if (s.kind() == TrainingSession.Kind.INNATE) {
            msg = new Msg("jjkmod.training.innate_done", com.jjkmod.core.innate.InnateRoster.defaults().get(s.technique())
                    .map(com.jjkmod.core.innate.Innate::name).orElse("?"));
        } else {
            ProgressionData d = ServerProgression.data(p);
            String id = s.technique();
            boolean hasScroll = hasScroll(p, id);
            TechniqueService.LearnResult r = ServerTechniques.SERVICE.completeTraining(d, id, p.isCreative(), s.preview(), hasScroll);
            if (r == TechniqueService.LearnResult.LEARNED) consumeScroll(p, id);
            String name = ServerTechniques.SERVICE.roster().get(id).map(Technique::name).orElse(id);
            msg = new Msg("jjkmod.training.result." + r.name().toLowerCase(), name,
                    String.valueOf((int) TechniqueService.FIRST_TRAINING_REWARD));
            JjkMod.LOGGER.debug("{} completed training {} -> {}", p.getGameProfile().name(), id, r);
        }
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
        sendStatus(p, a, msg);
        p.displayClientMessage(Component.translatable(msg.key(), (Object[]) msg.args()), false);
        ServerProgression.sync(p);
    }

    /** Leaves training now (menu button, or automatically after completion). */
    public static void leave(ServerPlayer p) {
        Active a = sessions.get(p.getUUID());
        if (a != null) finish(p, a, true);
    }

    private static void finish(ServerPlayer p, Active a, boolean teleportBack) {
        sessions.remove(p.getUUID());
        for (Entity e : a.entities) e.discard();
        // Summons created while practising stay in the training ground: remove them.
        String owner = AbilityEngine.ownerTag(p);
        for (Entity e : p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(64), en -> en.getTags().contains(owner))) e.discard();
        freeSlots.add(a.slot);
        restore(p, teleportBack);
        PacketHelper.send(p, new Payloads.TrainingStatus("", false));
    }

    private static boolean hasScroll(ServerPlayer p, String id) {
        var item = ModContent.SCROLLS.get(id);
        return item != null && p.getInventory().contains((ItemStack st) -> st.is(item.get()));
    }

    private static void consumeScroll(ServerPlayer p, String id) {
        if (p.isCreative()) return;
        var item = ModContent.SCROLLS.get(id);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item.get())) {
                st.shrink(1);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ snapshot / restore

    private static ReturnSnapshot snapshot(ServerPlayer p) {
        ReturnSnapshot s = new ReturnSnapshot();
        s.dimension = p.level().dimension().identifier().toString();
        s.x = p.getX();
        s.y = p.getY();
        s.z = p.getZ();
        s.yRot = p.getYRot();
        s.xRot = p.getXRot();
        s.health = p.getHealth();
        s.food = p.getFoodData().getFoodLevel();
        s.saturation = p.getFoodData().getSaturationLevel();
        s.air = p.getAirSupply();
        s.fireTicks = p.getRemainingFireTicks();
        for (MobEffectInstance inst : p.getActiveEffects()) {
            inst.getEffect().unwrapKey().ifPresent(k -> s.effects.add(new ReturnSnapshot.Effect(
                    k.identifier().toString(), inst.getDuration(), inst.getAmplifier(), inst.isAmbient(), inst.isVisible())));
        }
        return s;
    }

    /** Restores the saved legitimate state. Without a snapshot, falls back to the player's respawn point. */
    static void restore(ServerPlayer p, boolean teleport) {
        ReturnSnapshot s = ReturnSnapshot.fromJson(p.getData(ModAttachments.TRAINING_RETURN));
        p.setData(ModAttachments.TRAINING_RETURN, "");
        MinecraftServer server = p.level().getServer();
        if (s == null) {
            if (teleport && inTrainingDimension(p)) p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
            return;
        }
        p.removeAllEffects();
        for (ReturnSnapshot.Effect e : s.effects) {
            Identifier id = Identifier.tryParse(e.id);
            if (id == null) continue;
            BuiltInRegistries.MOB_EFFECT.get(id).ifPresent((Holder.Reference<MobEffect> h) ->
                    p.addEffect(new MobEffectInstance(h, e.duration, e.amplifier, e.ambient, e.visible)));
        }
        p.setHealth(Math.min(p.getMaxHealth(), Math.max(1f, s.health)));
        p.getFoodData().setFoodLevel(s.food);
        p.getFoodData().setSaturation(s.saturation);
        p.setAirSupply(s.air);
        p.setRemainingFireTicks(s.fireTicks);
        p.resetFallDistance();
        if (teleport) {
            Identifier dimId = Identifier.tryParse(s.dimension);
            ServerLevel dest = dimId == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
            if (dest == null || dest.dimension() == trainingKey) {
                p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
            } else {
                p.teleport(new TeleportTransition(dest, new Vec3(s.x, s.y, s.z), Vec3.ZERO, s.yRot, s.xRot,
                        TeleportTransition.DO_NOTHING));
            }
        }
    }

    // ------------------------------------------------------------------ protection events

    private static void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (inTrainingDimension(e.getEntity())) e.setCanceled(true); // nothing can be hurt or killed in training
    }

    private static void onAttack(AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Active a = sessions.get(p.getUUID());
        if (a == null || !e.getTarget().getTags().contains(DUMMY_TAG)) return;
        if (a.session.kind() == TrainingSession.Kind.COMBAT) {
            a.session.onDummyHit(p.getAttackStrengthScale(0.5f) >= 0.9f);
            sendStatus(p, a, null);
        }
    }

    private static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getPlayer() != null && inTrainingDimension(e.getPlayer())) e.setCanceled(true);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() != null && inTrainingDimension(e.getEntity())) e.setCanceled(true);
    }

    /** Dropping items in training is blocked; the stack is put back (cancelling alone would delete it). */
    private static void onToss(ItemTossEvent e) {
        if (!inTrainingDimension(e.getPlayer())) return;
        ItemStack stack = e.getEntity().getItem().copy();
        e.setCanceled(true);
        if (!e.getPlayer().getInventory().add(stack)) e.getPlayer().drop(stack, false);
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        // Crash/disconnect recovery: never resume a session, always return the player to their saved state.
        if (e.getEntity() instanceof ServerPlayer p && (inTrainingDimension(p) || !p.getData(ModAttachments.TRAINING_RETURN).isEmpty())) {
            restore(p, inTrainingDimension(p));
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        // Fired before the player is saved, so they are saved at their real location.
        if (e.getEntity() instanceof ServerPlayer p) {
            Active a = sessions.get(p.getUUID());
            if (a != null) finish(p, a, true);
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        // Defensive: death is impossible in training, but if it happened (e.g. /kill), restore the legitimate state.
        if (e.getEntity() instanceof ServerPlayer p && !p.getData(ModAttachments.TRAINING_RETURN).isEmpty()) {
            Active a = sessions.remove(p.getUUID());
            if (a != null) {
                for (Entity en : a.entities) en.discard();
                freeSlots.add(a.slot);
            }
            restore(p, inTrainingDimension(p));
        }
    }

    // ------------------------------------------------------------------ status to client

    /** A translatable status line, sent as key + string args so the client renders it in its own language. */
    record Msg(String key, String... args) {}

    private static void sendStatus(ServerPlayer p, Active a, Msg message) {
        TrainingSession s = a.session;
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("kind", s.kind().name());
        o.addProperty("technique", s.technique() == null ? "" : s.technique());
        o.addProperty("preview", s.preview());
        o.addProperty("objective", s.objective());
        o.addProperty("phase", s.phase().name());
        o.addProperty("practiceDone", s.practiceDone());
        o.addProperty("practiceNeeded", s.practiceNeeded());
        o.addProperty("failures", s.failures());
        o.addProperty("hits", s.hits());
        o.addProperty("timedHits", s.timedHits());
        o.addProperty("defends", s.defends());
        o.addProperty("abilitiesDone", s.abilitiesDone());
        o.addProperty("abilitiesTotal", s.abilitiesTotal());
        if (message != null) {
            o.addProperty("messageKey", message.key());
            com.google.gson.JsonArray args = new com.google.gson.JsonArray();
            for (String s2 : message.args()) args.add(s2);
            o.add("messageArgs", args);
        }
        PacketHelper.send(p, new Payloads.TrainingStatus(o.toString(), true));
    }
}
