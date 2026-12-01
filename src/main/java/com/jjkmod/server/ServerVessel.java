package com.jjkmod.server;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.jjkmod.JjkMod;
import com.jjkmod.content.CursedSpirit;
import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;
import com.jjkmod.core.vessel.CurseRewards;
import com.jjkmod.core.vessel.VesselRules;
import com.jjkmod.network.Payloads;
import com.jjkmod.registry.ModContent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Sukuna's fingers, the Vessel rejection/extraction flow, overload, curse rewards and Finger Bearer drops (spec 5, 13, 17). */
public final class ServerVessel {
    private ServerVessel() {}

    private static final Map<UUID, CurseRewards> rewards = new HashMap<>();
    /** Server/world override of the first-consumption acceptance chance (null = mode default). */
    private static Integer chanceOverride;
    private static Path settingsFile;

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerVessel::onPlayerTick);
        gameBus.addListener(ServerVessel::onDeath);
        gameBus.addListener(ServerVessel::onDrops);
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> rewards.remove(e.getEntity().getUUID()));
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> loadSettings(e.getServer()));
    }

    // ------------------------------------------------------------------ eating

    /** Right-click with a finger: vessels eat directly; first-timers get the extraction briefing first. */
    public static void onUse(ServerPlayer p, InteractionHand hand) {
        ProgressionData d = ServerProgression.data(p);
        if (VesselRules.isVessel(d, p.isCreative())) {
            eat(p, ServerProgression.energyMode(p), Rng.secure());
        } else {
            // Spec 5: teach the extraction before the risk, never during the countdown.
            PacketHelper.send(p, new Payloads.VesselEvent("briefing", VesselRules.countdownTicks(ServerProgression.energyMode(p)) / 20));
        }
    }

    /** Confirmed eat (after the briefing) or a vessel's direct eat. The finger must be in hand. */
    public static VesselRules.Outcome eat(ServerPlayer p, CursedEnergy.Mode mode, Rng rng) {
        InteractionHand hand = p.getMainHandItem().is(ModContent.SUKUNA_FINGER.get()) ? InteractionHand.MAIN_HAND
                : p.getOffhandItem().is(ModContent.SUKUNA_FINGER.get()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return null;
        ProgressionData d = ServerProgression.data(p);
        long now = p.level().getGameTime();
        int chance = mode == CursedEnergy.Mode.CREATIVE ? 100 : chanceOverride != null ? chanceOverride : VesselRules.defaultChancePercent(mode);
        boolean usingVessel = VesselRules.VESSEL.equals(ServerAbilities.SERVICE.activeInnate(d, mode == CursedEnergy.Mode.CREATIVE));
        VesselRules.Outcome out = VesselRules.consume(d, mode, now, chance, usingVessel, rng);
        boolean consumed = out != VesselRules.Outcome.RETRY_COOLDOWN && out != VesselRules.Outcome.BUSY;
        if (consumed && mode != CursedEnergy.Mode.CREATIVE) p.getItemInHand(hand).shrink(1); // never removed in Creative
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1f, 0.6f);
        switch (out) {
            case ACCEPTED -> {
                p.displayClientMessage(Component.translatable("jjkmod.vessel.accepted"), false);
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.5f, 1.4f);
                JjkMod.LOGGER.info("{} became Sukuna's Vessel{}", p.getGameProfile().name(), mode == CursedEnergy.Mode.CREATIVE ? " (Creative test)" : "");
            }
            case REJECTED -> {
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5f, 1f);
                PacketHelper.send(p, new Payloads.VesselEvent("rejection", VesselRules.countdownTicks(mode) / 20));
            }
            case FINGER_ADDED -> p.displayClientMessage(Component.translatable("jjkmod.vessel.finger_added", d.fingers, VesselRules.MAX_FINGERS), true);
            case OVERLOAD -> {
                p.displayClientMessage(Component.translatable("jjkmod.vessel.overload", (d.overloadUntil - now) / 20), false);
                ServerAbilities.applyStats(p, true);
            }
            case SURGE -> {
                d.energy = Math.min(ServerProgression.SERVICE.maxEnergy(d, mode == CursedEnergy.Mode.CREATIVE),
                        d.energy + ServerProgression.SERVICE.maxEnergy(d, false) * 0.25);
                p.displayClientMessage(Component.translatable("jjkmod.vessel.surge"), true);
            }
            case RETRY_COOLDOWN -> p.displayClientMessage(Component.translatable("jjkmod.vessel.retry", (d.vesselRetryAt - now + 19) / 20), true);
            case BUSY -> { }
        }
        ServerProgression.sync(p);
        return out;
    }

    // ------------------------------------------------------------------ rejection

    /** Extraction (pinch near the mouth and pull away, emergency menu, or key). Drops the finger. */
    public static VesselRules.Rejection extract(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        long now = p.level().getGameTime();
        VesselRules.Rejection r = VesselRules.extract(d, now);
        if (r == VesselRules.Rejection.EXTRACTED) {
            ItemEntity drop = new ItemEntity(p.level(), p.getX(), p.getY() + 1, p.getZ(), new ItemStack(ModContent.SUKUNA_FINGER.get()));
            p.level().addFreshEntity(drop);
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, VesselRules.EXTRACTION_WEAKNESS_TICKS, 0));
            p.displayClientMessage(Component.translatable("jjkmod.vessel.extracted"), false);
            PacketHelper.send(p, new Payloads.VesselEvent("extracted", 0));
            ServerProgression.sync(p);
        }
        return r;
    }

    /** The countdown ran out: fatal outside Creative (permanent in Hardcore by vanilla rules); harmless in Creative. */
    public static void failRejection(ServerPlayer p, CursedEnergy.Mode mode) {
        PacketHelper.send(p, new Payloads.VesselEvent("failed", 0));
        if (mode == CursedEnergy.Mode.CREATIVE) {
            p.displayClientMessage(Component.translatable("jjkmod.vessel.failed_creative"), false);
        } else {
            p.displayClientMessage(Component.translatable("jjkmod.vessel.failed"), false);
            p.hurtServer(p.level(), p.level().damageSources().wither(), Float.MAX_VALUE);
            if (p.isAlive()) p.kill(p.level()); // totems may intercept the first hit; the rejection is still fatal
        }
        ServerProgression.sync(p);
    }

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        ProgressionData d = ServerProgression.data(p);
        long now = p.level().getGameTime();
        if (d.rejectionUntil > 0) {
            VesselRules.Rejection r = VesselRules.tick(d, now);
            if (r == VesselRules.Rejection.FAILED) failRejection(p, ServerProgression.energyMode(p));
            else if ((d.rejectionUntil - now) % 20 == 0) {
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5f, 1.2f);
            }
        }
        // Overload: normal Sukuna is forced until the timer runs out, even across death or relog.
        if (d.overloadUntil > 0) {
            if (now < d.overloadUntil) {
                if (!"sukuna".equals(d.form)) {
                    d.form = "sukuna";
                    d.formSince = now;
                    ServerAbilities.applyStats(p, true);
                }
            } else {
                d.overloadUntil = 0;
                if ("sukuna".equals(d.form)) d.form = null;
                ServerAbilities.applyStats(p, true);
                p.displayClientMessage(Component.translatable("jjkmod.vessel.overload_end"), true);
                ServerProgression.sync(p);
            }
        }
    }

    // ------------------------------------------------------------------ curses

    /** Permanent capacity for defeating curses, with farming protection. */
    private static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof CursedSpirit curse && e.getSource().getEntity() instanceof ServerPlayer killer) {
            double gain = rewards.computeIfAbsent(killer.getUUID(), k -> new CurseRewards()).onKill(curse.grade(), killer.level().getGameTime());
            double added = CursedEnergy.addEarnedCapacity(ServerProgression.data(killer), gain);
            if (added > 0) {
                killer.displayClientMessage(Component.translatable("jjkmod.curse.capacity", String.format("%.0f", added)), true);
                ServerProgression.sync(killer);
            }
        }
    }

    /** Finger Bearers always drop a finger (renewable source, spec 17). */
    private static void onDrops(LivingDropsEvent e) {
        if (e.getEntity() instanceof CursedSpirit curse && curse.isFingerBearer()) {
            e.getDrops().add(new ItemEntity(curse.level(), curse.getX(), curse.getY() + 0.5, curse.getZ(),
                    new ItemStack(ModContent.SUKUNA_FINGER.get())));
        }
    }

    // ------------------------------------------------------------------ server settings (commands)

    public static Integer chanceOverride() { return chanceOverride; }

    public static void setChanceOverride(MinecraftServer server, Integer percent) {
        chanceOverride = percent;
        saveSettings(server);
    }

    private static void loadSettings(MinecraftServer server) {
        settingsFile = server.getWorldPath(LevelResource.ROOT).resolve("jjkmod_server.json");
        chanceOverride = null;
        try {
            if (Files.exists(settingsFile)) {
                JsonObject o = new Gson().fromJson(Files.readString(settingsFile, StandardCharsets.UTF_8), JsonObject.class);
                if (o != null && o.has("vesselChance")) chanceOverride = Math.max(0, Math.min(100, o.get("vesselChance").getAsInt()));
            }
        } catch (IOException | RuntimeException ex) {
            JjkMod.LOGGER.warn("Could not read {}: {}", settingsFile, ex.toString());
        }
    }

    private static void saveSettings(MinecraftServer server) {
        if (settingsFile == null) settingsFile = server.getWorldPath(LevelResource.ROOT).resolve("jjkmod_server.json");
        JsonObject o = new JsonObject();
        if (chanceOverride != null) o.addProperty("vesselChance", chanceOverride);
        try {
            Files.writeString(settingsFile, o.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            JjkMod.LOGGER.error("Could not save {}", settingsFile, ex);
        }
    }
}
