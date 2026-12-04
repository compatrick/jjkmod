package com.jjkmod.server;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.technique.BlackFlashWindow;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.core.technique.TechniqueService;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Universal technique casting (spec 12). One server pipeline for every input route: validate (learned, energy,
 * cooldown, mode), pay, apply. Inside a training session casts are free practice.
 */
public final class ServerTechniques {
    private ServerTechniques() {}

    public static final TechniqueService SERVICE = new TechniqueService(TechniqueRoster.defaults());

    public static final String RCT = "jjkmod:reverse_cursed_technique";
    public static final String SIMPLE_DOMAIN = "jjkmod:simple_domain";
    public static final String BLACK_FLASH = "jjkmod:black_flash";
    public static final String REINFORCEMENT = "jjkmod:ce_reinforcement";
    public static final String DETECTION = "jjkmod:ce_detection";
    public static final String BARRIER = "jjkmod:basic_barrier";

    /** Minimum ticks between cast requests per player (input-rate validation). */
    private static final int CAST_RATE_TICKS = 5;

    private static final Map<UUID, Long> lastCast = new HashMap<>();
    private static final Map<UUID, Long> simpleDomainUntil = new HashMap<>();
    private static final Map<UUID, Long> detectionUntil = new HashMap<>();
    private static final Map<UUID, BlackFlashWindow> blackFlash = new HashMap<>();
    /** Player -> game tick of a melee attack that resolved as Black Flash (damage is multiplied in the damage event). */
    private static final Map<UUID, Long> blackFlashHit = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerTechniques::onPlayerTick);
        gameBus.addListener(ServerTechniques::onAttack);
        gameBus.addListener(ServerTechniques::onDamage);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> forget(e.getEntity().getUUID()));
    }

    private static void forget(UUID id) {
        lastCast.remove(id);
        simpleDomainUntil.remove(id);
        detectionUntil.remove(id);
        blackFlash.remove(id);
        blackFlashHit.remove(id);
    }

    static long now(ServerPlayer p) {
        return p.level().getServer().overworld().getGameTime();
    }

    // ------------------------------------------------------------------ casting

    /** Handles a cast request from any input route. Returns the validation result (also shown to the player). */
    public static TechniqueService.CastCheck cast(ServerPlayer p, String id) {
        long now = now(p);
        Long last = lastCast.get(p.getUUID());
        if (last != null && now - last < CAST_RATE_TICKS) return TechniqueService.CastCheck.COOLDOWN;
        lastCast.put(p.getUUID(), now);
        return castAs(p, id, ServerProgression.energyMode(p));
    }

    /** The cast pipeline with an explicit mode (no rate limit). Used by {@link #cast} and by GameTests. */
    public static TechniqueService.CastCheck castAs(ServerPlayer p, String id, CursedEnergy.Mode mode) {
        // The Honored One challenge teaches and tests RCT itself: no learning or cost needed there (spec 7).
        if (RCT.equals(id) && ServerToji.onRct(p)) return TechniqueService.CastCheck.OK;
        long now = now(p);
        ProgressionData d = ServerProgression.data(p);
        // Binding Vow "Last Stand": no Reverse Cursed Technique while it is sworn (spec 18).
        if (RCT.equals(id) && !com.jjkmod.core.vow.VowRules.rctAllowed(d, mode == CursedEnergy.Mode.CREATIVE)) {
            p.displayClientMessage(Component.translatable("jjkmod.vow.rct_forbidden"), true);
            return TechniqueService.CastCheck.UNAVAILABLE;
        }
        boolean practice = TrainingManager.inSession(p);
        double max = ServerProgression.SERVICE.maxEnergy(d, mode == CursedEnergy.Mode.CREATIVE);
        TechniqueService.CastCheck check = SERVICE.check(d, id, mode, practice, now, max);
        if (check != TechniqueService.CastCheck.OK) {
            p.displayClientMessage(Component.translatable("jjkmod.cast." + check.name().toLowerCase(),
                    SERVICE.roster().get(id).map(Technique::name).orElse(id),
                    (SERVICE.cooldownRemaining(d, id, now) + 19) / 20), true);
            return check;
        }
        Technique t = SERVICE.roster().get(id).orElseThrow();
        if (!apply(p, t, mode, now)) return TechniqueService.CastCheck.UNAVAILABLE; // e.g. barrier had no room
        SERVICE.commit(d, id, mode, practice, now, max);
        TrainingManager.onCast(p, id);
        ServerProgression.sync(p);
        return check;
    }

    private static boolean apply(ServerPlayer p, Technique t, CursedEnergy.Mode mode, long now) {
        ServerLevel level = p.level();
        switch (t.id()) {
            case RCT -> {
                p.heal((float) t.power());
                particles(level, ParticleTypes.HEART, p, 6, 0.4);
                particles(level, ParticleTypes.END_ROD, p, 14, 0.6);
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.4f);
            }
            case SIMPLE_DOMAIN -> {
                UUID id = p.getUUID();
                if (mode == CursedEnergy.Mode.CREATIVE && isSimpleDomainActive(p)) {
                    simpleDomainUntil.remove(id); // Creative: unlimited duration, recast to dismiss
                    return true;
                }
                long until = mode == CursedEnergy.Mode.CREATIVE ? Long.MAX_VALUE : now + t.durationTicks(mode);
                simpleDomainUntil.put(id, until);
                sound(p, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
            }
            case BLACK_FLASH -> {
                blackFlash.computeIfAbsent(p.getUUID(), k -> new BlackFlashWindow()).prime(now);
                particles(level, ParticleTypes.SQUID_INK, p, 8, 0.3);
                sound(p, SoundEvents.EVOKER_PREPARE_ATTACK, 0.6f, 1.8f);
            }
            case REINFORCEMENT -> {
                int dur = (int) t.durationTicks(mode);
                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, dur, 0));
                p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, dur, 0));
                particles(level, ParticleTypes.ELECTRIC_SPARK, p, 20, 0.5);
                sound(p, SoundEvents.BEACON_POWER_SELECT, 0.8f, 1.2f);
            }
            case DETECTION -> {
                detectionUntil.put(p.getUUID(), now + t.durationTicks(mode));
                revealCurses(p, t.power());
                sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.6f, 1.5f);
            }
            case BARRIER -> {
                if (!raiseBarrier(p, (int) t.power(), (int) t.durationTicks(mode))) {
                    p.displayClientMessage(Component.translatable("jjkmod.cast.barrier_blocked"), true);
                    return false;
                }
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.7f);
            }
            default -> {
                return false;
            }
        }
        p.displayClientMessage(Component.translatable("jjkmod.cast.ok", t.name()), true);
        return true;
    }

    // ------------------------------------------------------------------ simple domain

    /** Ends active technique states (Technique Extinguishment, Judgment, Inverted Spear of Heaven). */
    public static void cancelStates(ServerPlayer p) {
        simpleDomainUntil.remove(p.getUUID());
        detectionUntil.remove(p.getUUID());
        blackFlash.remove(p.getUUID());
    }

    public static boolean isSimpleDomainActive(ServerPlayer p) {
        Long until = simpleDomainUntil.get(p.getUUID());
        return until != null && now(p) < until;
    }

    /**
     * A domain's sure-hit was blocked: strong domains wear Simple Domain down (spec 12: "strong domains can overwhelm
     * it; not invulnerability"). Creative's unlimited Simple Domain isn't drained. Returns true if it just broke.
     */
    public static boolean drainSimpleDomain(ServerPlayer p, long ticks) {
        Long until = simpleDomainUntil.get(p.getUUID());
        if (until == null || until == Long.MAX_VALUE) return false;
        long left = until - ticks;
        simpleDomainUntil.put(p.getUUID(), left);
        if (now(p) >= left) {
            simpleDomainUntil.remove(p.getUUID());
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("jjkmod.domain.simple_broken"), true);
            sound(p, SoundEvents.GLASS_BREAK, 1f, 0.8f);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ detection

    /** Marks curses (hostile mobs, training targets) with particles only this player can see. */
    private static void revealCurses(ServerPlayer p, double radius) {
        AABB box = p.getBoundingBox().inflate(radius);
        List<LivingEntity> found = p.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != p && e.isAlive() && (e instanceof Monster || TrainingManager.isHiddenTarget(e)));
        for (LivingEntity e : found) {
            com.jjkmod.server.Fx.send(p.level(), p, ParticleTypes.SOUL_FIRE_FLAME, true, true,
                    e.getX(), e.getY() + e.getBbHeight() + 0.4, e.getZ(), 6, 0.15, 0.25, 0.15, 0.01);
            TrainingManager.onCurseDetected(p, e);
        }
    }

    // ------------------------------------------------------------------ barrier

    /** Fills empty space only, respecting build protection; blocks remove themselves after the duration. */
    private static boolean raiseBarrier(ServerPlayer p, int width, int duration) {
        ServerLevel level = p.level();
        Direction facing = p.getDirection();
        Direction side = facing.getClockWise();
        BlockPos base = p.blockPosition().relative(facing, 2);
        BlockState veil = ModContent.BARRIER_VEIL.get().defaultBlockState();
        int placed = 0;
        int half = width / 2;
        for (int dx = -half; dx <= half; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                BlockPos pos = base.relative(side, dx).above(dy);
                if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) continue;
                if (!level.mayInteract(p, pos) || !p.mayBuild()) continue;
                if (level.setBlock(pos, veil, net.minecraft.world.level.block.Block.UPDATE_ALL)) {
                    level.scheduleTick(pos, veil.getBlock(), Math.max(1, duration));
                    placed++;
                }
            }
        }
        return placed > 0;
    }

    // ------------------------------------------------------------------ black flash

    /** Melee attack: resolve Black Flash timing. Fires even when damage is later cancelled (training dummies). */
    private static void onAttack(AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        BlackFlashWindow w = blackFlash.get(p.getUUID());
        if (w == null) return;
        long now = now(p);
        BlackFlashWindow.Result r = w.strike(now);
        if (r == BlackFlashWindow.Result.BLACK_FLASH) {
            blackFlashHit.put(p.getUUID(), now);
            ServerAdvancements.award(p, "black_flash");
            ServerVoice.play(p, "black_flash");
            Entity target = e.getTarget();
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() / 2,
                    target.getZ(), 30, 0.3, 0.3, 0.3, 0.15);
            com.jjkmod.server.Fx.send(p.level(), ParticleTypes.CRIT, target.getX(), target.getY() + target.getBbHeight() / 2,
                    target.getZ(), 20, 0.4, 0.4, 0.4, 0.3);
            sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
            p.displayClientMessage(Component.translatable("jjkmod.cast.black_flash"), true);
            TrainingManager.onBlackFlash(p, target);
        } else if (r != BlackFlashWindow.Result.NOT_PRIMED) {
            p.displayClientMessage(Component.translatable("jjkmod.cast.black_flash_" + r.name().toLowerCase()), true);
        }
    }

    private static void onDamage(LivingDamageEvent.Pre e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || e.getSource().getDirectEntity() != p) return;
        Long hit = blackFlashHit.remove(p.getUUID());
        if (hit != null && now(p) - hit <= 1) {
            double mult = SERVICE.roster().get(BLACK_FLASH).map(Technique::power).orElse(1.0);
            e.setNewDamage((float) (e.getNewDamage() * mult));
        }
    }

    // ------------------------------------------------------------------ ticking visuals

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        long now = now(p);
        if (now % 10 == 0 && isSimpleDomainActive(p)) {
            double r = SERVICE.roster().get(SIMPLE_DOMAIN).map(Technique::power).orElse(5.0);
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI * 2 / 24;
                com.jjkmod.server.Fx.send(p.level(), ParticleTypes.END_ROD, p.getX() + Math.cos(a) * r, p.getY() + 0.1,
                        p.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
        Long det = detectionUntil.get(p.getUUID());
        if (det != null) {
            if (now >= det) detectionUntil.remove(p.getUUID());
            else if (now % 20 == 0) revealCurses(p, SERVICE.roster().get(DETECTION).map(Technique::power).orElse(32.0));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void particles(ServerLevel level, net.minecraft.core.particles.SimpleParticleType type,
                                  ServerPlayer p, int count, double spread) {
        com.jjkmod.server.Fx.send(level, type, p.getX(), p.getY() + 1.0, p.getZ(), count, spread, spread, spread, 0.02);
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, vol, pitch);
    }

    /** Black Flash priming state for the HUD timing indicator (ticks since prime, -1 if none). */
    public static long blackFlashElapsed(ServerPlayer p) {
        BlackFlashWindow w = blackFlash.get(p.getUUID());
        return w == null ? -1 : w.elapsed(now(p));
    }
}
