package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.challenge.Purple200;
import com.jjkmod.core.challenge.TojiChallenge;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The 200% Hollow Purple (spec 7): Blue and Red combine into a charge (30/45/60 s); cast again to release it forward.
 * Cost and cooldown apply on release. The crater is carved over many ticks within a per-tick block budget, never
 * touches unbreakable or spawn-protected blocks, and can be disabled per server. The Toji-challenge version is free,
 * quick (5 s), terrain-safe and only checks whether it hit Toji.
 */
public final class ServerPurple {
    private ServerPurple() {}

    static final class Charge {
        final boolean tutorial;
        final CursedEnergy.Mode mode;
        final long start;
        final int ticks;

        Charge(boolean tutorial, CursedEnergy.Mode mode, long start, int ticks) {
            this.tutorial = tutorial;
            this.mode = mode;
            this.start = start;
            this.ticks = ticks;
        }

        double progress(long now) { return Math.min(1, (now - start) / (double) ticks); }
    }

    /** A crater being carved: a cube scan of the sphere, resumed each tick. */
    static final class Crater {
        final ServerLevel level;
        final BlockPos center;
        final int radius;
        final UUID owner;
        long index;
        final long total;

        Crater(ServerLevel level, BlockPos center, int radius, UUID owner) {
            this.level = level;
            this.center = center;
            this.radius = radius;
            this.owner = owner;
            long side = 2L * radius + 1;
            this.total = side * side * side;
        }
    }

    private static final Map<UUID, Charge> charges = new HashMap<>();
    private static final List<Crater> craters = new ArrayList<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerPurple::onServerTick);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> charges.remove(e.getEntity().getUUID()));
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> charges.remove(e.getEntity().getUUID()));
    }

    public static boolean charging(ServerPlayer p) {
        return charges.containsKey(p.getUUID());
    }

    public static void cancel(ServerPlayer p) {
        charges.remove(p.getUUID());
    }

    /** Ability "purple_200" (sign: clap) or the menu: first use starts the charge, a use when charged releases it. */
    public static boolean trigger(ServerPlayer p, boolean tutorial) {
        return triggerAs(p, tutorial, ServerProgression.energyMode(p));
    }

    public static boolean triggerAs(ServerPlayer p, boolean tutorial, CursedEnergy.Mode mode) {
        long now = ServerAbilities.now(p);
        Charge c = charges.get(p.getUUID());
        if (c != null) {
            if (c.progress(now) < 1) {
                p.displayClientMessage(Component.translatable("jjkmod.purple.charging", Math.round(c.progress(now) * 100)), true);
                return false;
            }
            release(p, c, now);
            return true;
        }
        if (!tutorial) {
            ProgressionData d = ServerProgression.data(p);
            double max = ServerProgression.SERVICE.maxEnergy(d, mode == CursedEnergy.Mode.CREATIVE);
            String innate = ServerAbilities.SERVICE.activeInnate(d, p.isCreative());
            boolean honored = TojiChallenge.HONORED_ONE.equals(innate) || com.jjkmod.core.ability.AbilityService.GOD.equals(innate);
            Purple200.Check check = Purple200.check(d, mode, now, max, honored);
            if (check != Purple200.Check.OK) {
                Long ready = d.cooldowns.get(Purple200.ID);
                p.displayClientMessage(Component.translatable("jjkmod.purple." + check.name().toLowerCase(),
                        ready == null ? 0 : Math.max(0, (ready - now + 19) / 20)), true);
                return false;
            }
        }
        // Binding Vow "Maximum Output": a longer charge for a stronger blast (never in the Toji tutorial).
        double chargeFactor = tutorial ? 1 : com.jjkmod.core.vow.VowRules.chargeFactor(ServerProgression.data(p), mode == CursedEnergy.Mode.CREATIVE);
        charges.put(p.getUUID(), new Charge(tutorial, mode, now, tutorial ? Purple200.TUTORIAL_CHARGE_TICKS : (int) Math.round(Purple200.chargeTicks(mode) * chargeFactor)));
        p.level().playSound(null, p.blockPosition(), com.jjkmod.registry.ModSounds.PURPLE_CHARGE.get(), SoundSource.PLAYERS, 1.5f, 0.5f);
        p.displayClientMessage(Component.translatable("jjkmod.purple.start"), true);
        return true;
    }

    private static void release(ServerPlayer p, Charge c, long now) {
        charges.remove(p.getUUID());
        ServerLevel level = p.level();
        Vec3 from = p.getEyePosition();
        Vec3 dir = p.getLookAngle().normalize();
        level.playSound(null, p.blockPosition(), com.jjkmod.registry.ModSounds.PURPLE_RELEASE.get(), SoundSource.PLAYERS, 3f, 0.5f);
        ServerVoice.play(p, "hollow_purple");
        // The beam: a white core with a swirling purple shell.
        for (int i = 2; i < 80; i += 2) {
            Vec3 at = from.add(dir.scale(i));
            com.jjkmod.server.Fx.send(level, ParticleTypes.END_ROD, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0.01);
            com.jjkmod.server.Fx.send(level, new DustParticleOptions(0x9B30FF, 2.5f), at.x, at.y, at.z, 6, 0.8, 0.8, 0.8, 0);
        }
        if (c.tutorial) {
            ServerToji.onFinisherRelease(p, from, dir);
            PacketHelper.send(p, new Payloads.ChallengeStatus("purple", "released", 100, 0));
            return;
        }
        ProgressionData d = ServerProgression.data(p);
        double max = ServerProgression.SERVICE.maxEnergy(d, c.mode == CursedEnergy.Mode.CREATIVE);
        if (!Purple200.commit(d, c.mode, now, max)) {
            p.displayClientMessage(Component.translatable("jjkmod.purple.no_energy", 0), true);
            PacketHelper.send(p, new Payloads.ChallengeStatus("purple", "fizzled", 0, 0));
            return;
        }
        ServerProgression.sync(p);
        int radius = Purple200.radius(c.mode, ServerSettings.purpleCreativeRadius());
        HitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(160)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 impact = hit.getType() == HitResult.Type.MISS ? from.add(dir.scale(160)) : hit.getLocation();
        detonate(p, level, impact, radius, com.jjkmod.core.vow.VowRules.chargedDamageFactor(d, c.mode == CursedEnergy.Mode.CREATIVE));
        if (c.mode != CursedEnergy.Mode.CREATIVE) ServerAdvancements.award(p, "two_hundred_percent");
        PacketHelper.send(p, new Payloads.ChallengeStatus("purple", "released", 100, 0));
    }

    /** Damage (respecting PvP) and the queued crater. */
    static void detonate(ServerPlayer p, ServerLevel level, Vec3 impact, int radius) {
        detonate(p, level, impact, radius, 1);
    }

    static void detonate(ServerPlayer p, ServerLevel level, Vec3 impact, int radius, double damageFactor) {
        com.jjkmod.server.Fx.send(level, ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y, impact.z, 6, radius / 6.0, radius / 6.0, radius / 6.0, 0);
        com.jjkmod.server.Fx.send(level, net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), impact.x, impact.y, impact.z, 3, 0, 0, 0, 0);
        com.jjkmod.server.Fx.send(level, new DustParticleOptions(0x9B30FF, 4f), impact.x, impact.y, impact.z, 400, radius / 3.0, radius / 3.0, radius / 3.0, 0);
        level.playSound(null, BlockPos.containing(impact), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f, 0.4f);
        boolean pvp = level.isPvpAllowed();
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos.containing(impact)).inflate(radius))) {
            if (t == p) continue;
            if (t instanceof Player && !pvp) continue;
            double dmg = Purple200.damageAt(t.position().distanceTo(impact), radius) * damageFactor;
            if (dmg > 0) t.hurtServer(level, level.damageSources().indirectMagic(p, p), (float) dmg);
        }
        if (ServerSettings.purpleTerrain()) craters.add(new Crater(level, BlockPos.containing(impact), radius, p.getUUID()));
        JjkMod.LOGGER.info("{} fired a 200% Hollow Purple (radius {}) at {}", p.getGameProfile().name(), radius, BlockPos.containing(impact));
    }

    private static void onServerTick(ServerTickEvent.Post e) {
        if (!charges.isEmpty()) {
            Iterator<Map.Entry<UUID, Charge>> it = charges.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                ServerPlayer p = e.getServer().getPlayerList().getPlayer(entry.getKey());
                Charge c = entry.getValue();
                if (p == null || !p.isAlive()) {
                    it.remove();
                    continue;
                }
                long now = ServerAbilities.now(p);
                double prog = c.progress(now);
                if (now - c.start > c.ticks + Purple200.HOLD_TICKS && !c.tutorial) {
                    it.remove(); // held too long: fizzles harmlessly, nothing paid
                    p.displayClientMessage(Component.translatable("jjkmod.purple.fizzled"), true);
                    PacketHelper.send(p, new Payloads.ChallengeStatus("purple", "fizzled", 0, 0));
                    continue;
                }
                if (now % 2 == 0) {
                    Vec3 right = p.getLookAngle().cross(new Vec3(0, 1, 0)).normalize().scale(0.6);
                    Vec3 hand = p.position().add(0, 1.2, 0).add(p.getLookAngle().scale(0.6));
                    com.jjkmod.server.Fx.send(p.level(), new DustParticleOptions(0x3060FF, 1.2f), hand.x - right.x, hand.y, hand.z - right.z, 2, 0.05, 0.05, 0.05, 0);
                    com.jjkmod.server.Fx.send(p.level(), new DustParticleOptions(0xFF3030, 1.2f), hand.x + right.x, hand.y, hand.z + right.z, 2, 0.05, 0.05, 0.05, 0);
                    if (prog >= 1) com.jjkmod.server.Fx.send(p.level(), new DustParticleOptions(0x9B30FF, 2f), hand.x, hand.y, hand.z, 4, 0.15, 0.15, 0.15, 0);
                }
                if (now % 5 == 0) PacketHelper.send(p, new Payloads.ChallengeStatus("purple", prog >= 1 ? "ready" : "charging", (int) Math.floor(prog * 100), 0));
            }
        }
        if (!craters.isEmpty()) carve(craters.get(0));
    }

    /** Longest single tick a crater has spent carving since the last reset, in nanoseconds (performance tests). */
    static long maxCarveNanos;
    /** Ticks spent carving since the last reset. */
    static int carveTicks;

    public static long takeMaxCarveNanos() {
        long n = maxCarveNanos;
        maxCarveNanos = 0;
        carveTicks = 0;
        return n;
    }

    public static int carveTicks() {
        return carveTicks;
    }

    /** Queues a crater directly (GameTests; the blast itself goes through detonate). */
    public static void queueCrater(ServerLevel level, BlockPos center, int radius, UUID owner) {
        craters.add(new Crater(level, center, radius, owner));
    }

    /**
     * Carves the next part of a crater. Two limits per tick, whichever comes first: a number of cells scanned
     * ({@code purpleBlocksPerTick}) and server-thread time ({@code purpleMillisPerTick}, default 10 ms of the 50 ms tick),
     * so even a 50-block blast through solid stone never stalls the server; it just takes a few more ticks.
     */
    private static void carve(Crater c) {
        long start = System.nanoTime();
        long deadline = start + ServerSettings.purpleMillisPerTick() * 1_000_000L;
        int budget = ServerSettings.purpleBlocksPerTick();
        int edits = 0;
        int r = c.radius;
        long side = 2L * r + 1;
        long r2 = (long) r * r;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        ServerPlayer owner = c.level.getServer().getPlayerList().getPlayer(c.owner);
        BlockState air = Blocks.AIR.defaultBlockState();
        while (budget-- > 0 && c.index < c.total) {
            long i = c.index++;
            int dx = (int) (i % side) - r;
            int dz = (int) ((i / side) % side) - r;
            int dy = (int) (i / (side * side)) - r;
            if ((long) dx * dx + (long) dy * dy + (long) dz * dz > r2) continue;
            pos.set(c.center.getX() + dx, c.center.getY() + dy, c.center.getZ() + dz);
            if (!c.level.isInWorldBounds(pos) || !c.level.isLoaded(pos)) continue;
            BlockState s = c.level.getBlockState(pos);
            if (s.isAir() || s.getDestroySpeed(c.level, pos) < 0) continue;
            if (owner != null && c.level.getServer().isUnderSpawnProtection(c.level, pos, owner)) continue;
            c.level.setBlock(pos, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            if ((++edits & 63) == 0 && System.nanoTime() > deadline) break;
        }
        if (c.index >= c.total) craters.remove(c);
        long spent = System.nanoTime() - start;
        maxCarveNanos = Math.max(maxCarveNanos, spent);
        carveTicks++;
    }

    /** GameTests: blocks still to scan in queued craters. */
    public static long pendingCraterCells() {
        long n = 0;
        for (Crater c : craters) n += c.total - c.index;
        return n;
    }
}
