package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.content.MahoragaBoss;
import com.jjkmod.content.Owners;
import com.jjkmod.core.challenge.MahoragaRitual;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The Choosing Ritual (spec 6): Mahoraga appears calm, the wheel turns for 5 s, and it chooses or rejects. Rejections
 * fill a patience meter (with warnings); at the threshold it fights. Defeat resets patience and improves the next
 * ritual but never grants ownership. Creative never angers Mahoraga.
 */
public final class ServerMahoraga {
    private ServerMahoraga() {}

    private static final double LEASH = 64;

    static final class Ritual {
        final ServerLevel level;
        final CursedEnergy.Mode mode;
        final long decideAt;
        UUID entity;
        boolean fighting;
        Rng rng = Rng.secure();

        Ritual(ServerLevel level, CursedEnergy.Mode mode, long decideAt) {
            this.level = level;
            this.mode = mode;
            this.decideAt = decideAt;
        }
    }

    private static final Map<UUID, Ritual> rituals = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerMahoraga::onServerTick);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) end(p, false); });
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) end(p, false); });
    }

    public static boolean active(ServerPlayer p) {
        return rituals.containsKey(p.getUUID());
    }

    public static boolean startRitual(ServerPlayer p) {
        return startRitualAs(p, ServerProgression.energyMode(p), Rng.secure());
    }

    /** Explicit mode and random source (GameTests). */
    public static boolean startRitualAs(ServerPlayer p, CursedEnergy.Mode mode, Rng rng) {
        if (active(p) || ServerToji.active(p) || TrainingManager.inSession(p)) {
            p.displayClientMessage(Component.translatable("jjkmod.mahoraga.busy"), true);
            return false;
        }
        if (ServerToji.vanillaBossNearby(p)) {
            p.displayClientMessage(Component.translatable("jjkmod.toji.entry.boss_nearby"), true);
            return false;
        }
        ProgressionData d = ServerProgression.data(p);
        long now = ServerAbilities.now(p);
        MahoragaRitual.Outcome pre = MahoragaRitual.precheck(d, mode, now);
        if (pre == MahoragaRitual.Outcome.ALREADY_OWNED) {
            p.displayClientMessage(Component.translatable("jjkmod.mahoraga.already"), true);
            return false;
        }
        if (pre == MahoragaRitual.Outcome.COOLDOWN) {
            p.displayClientMessage(Component.translatable("jjkmod.mahoraga.cooldown", (d.mahoragaRetryAt - now + 19) / 20), true);
            return false;
        }
        MahoragaBoss m = ModContent.MAHORAGA.get().create(p.level(), EntitySpawnReason.EVENT);
        if (m == null) return false;
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        if (look.lengthSqr() < 1e-4) look = new Vec3(0, 0, 1);
        Vec3 at = p.position().add(look.scale(5));
        m.snapTo(at.x, p.getY(), at.z, p.getYRot() + 180, 0);
        Owners.set(m, p.getUUID());
        m.setCustomName(Component.translatable("entity.jjkmod.mahoraga"));
        m.calm();
        p.level().addFreshEntity(m);
        Ritual r = new Ritual(p.level(), mode, now + MahoragaRitual.RITUAL_TICKS);
        r.entity = m.getUUID();
        r.rng = rng;
        rituals.put(p.getUUID(), r);
        p.level().playSound(null, m.blockPosition(), com.jjkmod.registry.ModSounds.MAHORAGA_WHEEL.get(), SoundSource.HOSTILE, 3f, 0.5f);
        p.displayClientMessage(Component.translatable("jjkmod.mahoraga.appears"), false);
        PacketHelper.send(p, new Payloads.ChallengeStatus("mahoraga", "ritual", MahoragaRitual.RITUAL_TICKS / 20, 0));
        return true;
    }

    private static MahoragaBoss entity(Ritual r) {
        return r.entity != null && r.level.getEntity(r.entity) instanceof MahoragaBoss m ? m : null;
    }

    /** Resolves the ritual now (GameTests skip the 5 s wheel turn with this). */
    public static MahoragaRitual.Outcome decideNow(ServerPlayer p) {
        Ritual r = rituals.get(p.getUUID());
        if (r == null || r.fighting) return null;
        return decide(p, r);
    }

    private static MahoragaRitual.Outcome decide(ServerPlayer p, Ritual r) {
        ProgressionData d = ServerProgression.data(p);
        long now = ServerAbilities.now(p);
        boolean tenShadows = d.owned.contains(MahoragaRitual.TEN_SHADOWS) || (r.mode == CursedEnergy.Mode.CREATIVE);
        MahoragaRitual.Outcome out = MahoragaRitual.decide(d, r.mode, now, tenShadows, ServerSettings.get().mahoragaChance,
                ServerSettings.mahoragaCreativeChance(), r.rng);
        MahoragaBoss m = entity(r);
        switch (out) {
            case ACCEPTED -> {
                if (m != null) {
                    com.jjkmod.server.Fx.send(r.level, new DustParticleOptions(0xFFD040, 2f), m.getX(), m.getY() + 2, m.getZ(), 120, 1, 1.5, 1, 0);
                    m.discard();
                }
                rituals.remove(p.getUUID());
                p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 0.8f);
                p.displayClientMessage(Component.translatable(r.mode == CursedEnergy.Mode.CREATIVE ? "jjkmod.mahoraga.accepted_creative" : "jjkmod.mahoraga.accepted"), false);
                JjkMod.LOGGER.info("{} was accepted by Mahoraga{}", p.getGameProfile().name(), r.mode == CursedEnergy.Mode.CREATIVE ? " (Creative test)" : "");
                PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
            }
            case REJECTED -> {
                if (m != null) {
                    com.jjkmod.server.Fx.send(r.level, ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 1.5, m.getZ(), 40, 0.6, 1, 0.6, 0.02);
                    m.discard();
                }
                rituals.remove(p.getUUID());
                if (r.mode == CursedEnergy.Mode.CREATIVE) {
                    p.displayClientMessage(Component.translatable("jjkmod.mahoraga.rejected_creative"), false);
                } else {
                    int left = MahoragaRitual.threshold(r.mode) - d.mahoragaRejections;
                    p.displayClientMessage(Component.translatable(left <= 2 ? "jjkmod.mahoraga.rejected_warning" : "jjkmod.mahoraga.rejected",
                            d.mahoragaRejections, MahoragaRitual.threshold(r.mode), MahoragaRitual.retryTicks(r.mode) / 20), false);
                }
                PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
            }
            case ENRAGED -> {
                r.fighting = true;
                if (m != null) m.enrage(r.mode, MahoragaRitual.bossHealth(r.mode));
                p.displayClientMessage(Component.translatable("jjkmod.mahoraga.enraged"), false);
                ServerAdvancements.awardAs(p, "testing_his_patience", r.mode);
                JjkMod.LOGGER.info("Mahoraga lost patience with {}", p.getGameProfile().name());
                PacketHelper.send(p, new Payloads.ChallengeStatus("mahoraga", "fight", 0, 100));
            }
            default -> {
                if (m != null) m.discard();
                rituals.remove(p.getUUID());
            }
        }
        ServerProgression.sync(p);
        return out;
    }

    /** Called by the boss when it dies. */
    public static void onDefeated(MahoragaBoss m, Entity killer) {
        ServerPlayer p = m.summoner();
        if (p == null) return;
        Ritual r = rituals.remove(p.getUUID());
        if (r == null) return;
        MahoragaRitual.onDefeated(ServerProgression.data(p));
        ServerAdvancements.awardAs(p, "against_all_odds", r.mode);
        p.displayClientMessage(Component.translatable("jjkmod.mahoraga.defeated", MahoragaRitual.DEFEAT_BONUS), false);
        PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
        ServerProgression.sync(p);
    }

    /** Ends a ritual without a result (logout, death, leaving): an angry Mahoraga calms to half patience. */
    public static void end(ServerPlayer p, boolean silent) {
        Ritual r = rituals.remove(p.getUUID());
        if (r == null) return;
        MahoragaBoss m = entity(r);
        if (m != null) m.discard();
        if (r.fighting) MahoragaRitual.onFightAbandoned(ServerProgression.data(p), r.mode);
        if (!silent) PacketHelper.send(p, new Payloads.ChallengeStatus("none", "", 0, 0));
    }

    private static void onServerTick(ServerTickEvent.Post e) {
        if (rituals.isEmpty()) return;
        MinecraftServer server = e.getServer();
        java.util.List<Runnable> later = new java.util.ArrayList<>();
        Iterator<Map.Entry<UUID, Ritual>> it = rituals.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Ritual r = entry.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            MahoragaBoss m = entity(r);
            if (p == null) {
                if (m != null) m.discard();
                it.remove();
                continue;
            }
            if (!p.isAlive() || m == null || p.level() != r.level || p.distanceTo(m) > LEASH) {
                later.add(() -> {
                    end(p, false);
                    p.displayClientMessage(Component.translatable("jjkmod.mahoraga.left"), false);
                });
                continue;
            }
            if (!r.fighting && ServerAbilities.now(p) >= r.decideAt) later.add(() -> decide(p, r));
            else if (r.fighting && ServerAbilities.now(p) % 10 == 0) {
                PacketHelper.send(p, new Payloads.ChallengeStatus("mahoraga", "fight", 0, Math.round(100 * m.getHealth() / m.getMaxHealth())));
            }
        }
        later.forEach(Runnable::run);
    }

    public static void setChance(MinecraftServer server, Integer percent) {
        ServerSettings.get().mahoragaChance = percent;
        ServerSettings.save(server);
    }

    public static void setCreativeChance(MinecraftServer server, Integer percent) {
        ServerSettings.get().mahoragaCreativeChance = percent;
        ServerSettings.save(server);
    }
}
