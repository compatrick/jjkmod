package com.jjkmod.server;

import com.jjkmod.core.fx.FxRules;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Every Jujutsu VR particle effect goes through here (same arguments as {@code ServerLevel.sendParticles}). Each
 * nearby player gets the burst scaled by their own graphics preset, and players with "reduce flashes" never get flash
 * particles. Gameplay is identical on every preset.
 */
public final class Fx {
    private Fx() {}

    /** Players further than this from a burst don't receive it (vanilla's normal particle range is 32). */
    private static final double RANGE = 64;
    private static final Map<UUID, FxRules.Prefs> prefs = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> prefs.remove(e.getEntity().getUUID()));
    }

    public static void setPrefs(ServerPlayer p, FxRules.Prefs pr) {
        prefs.put(p.getUUID(), pr == null ? FxRules.Prefs.DEFAULT : pr);
    }

    public static FxRules.Prefs prefs(ServerPlayer p) {
        return prefs.getOrDefault(p.getUUID(), FxRules.Prefs.DEFAULT);
    }

    static boolean isFlash(ParticleOptions o) {
        return o.getType() == ParticleTypes.FLASH || o.getType() == ParticleTypes.EXPLOSION_EMITTER
                || (o instanceof ColorParticleOption c && c.getType() == ParticleTypes.FLASH);
    }

    /** A burst only {@code viewer} sees (e.g. detection highlights), scaled by their preset. */
    public static <T extends ParticleOptions> boolean send(ServerLevel level, ServerPlayer viewer, T options, boolean overrideLimiter,
                                                           boolean alwaysShow, double x, double y, double z, int count,
                                                           double dx, double dy, double dz, double speed) {
        FxRules.Prefs pr = prefs(viewer);
        if (isFlash(options) && pr.reduceFlashes()) return false;
        return level.sendParticles(viewer, options, overrideLimiter, alwaysShow, x, y, z, FxRules.scaledCount(count, pr.preset()), dx, dy, dz, speed);
    }

    public static <T extends ParticleOptions> int send(ServerLevel level, T options, double x, double y, double z, int count,
                                                       double dx, double dy, double dz, double speed) {
        int sent = 0;
        boolean flash = isFlash(options);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(x, y, z) > RANGE * RANGE) continue;
            FxRules.Prefs pr = prefs(p);
            if (flash && pr.reduceFlashes()) continue;
            int n = FxRules.scaledCount(count, pr.preset());
            if (n > 0 && level.sendParticles(p, options, false, false, x, y, z, n, dx, dy, dz, speed)) sent += n;
        }
        return sent;
    }
}
