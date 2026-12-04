package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.hardcore.EligibilityStore;
import com.jjkmod.core.hardcore.HardcoreRules;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.nio.file.Path;

/**
 * Secret Hardcore progression (spec 16): judges every player at a Dragon kill, shows the matching ending, records
 * the unlock (outside any world) when the player accepts it, and forbids Creative in Hardcore worlds.
 */
public final class ServerHardcore {
    private ServerHardcore() {}

    /** Players this far from the Dragon in the End count as having defeated it. */
    private static final double FIGHT_RADIUS = 256;
    private static EligibilityStore store;

    public static Path file() {
        return FMLPaths.GAMEDIR.get().resolve("jjkmod").resolve("hardcore_eligibility.json");
    }

    /** GameTests: use a throwaway eligibility file instead of the real one. */
    public static synchronized void useStoreForTests(Path file) {
        store = new EligibilityStore(file);
    }

    /** Spec 16: Hardcore worlds never allow Creative (spectator after death stays allowed). */
    public static boolean blocksSwitch(boolean hardcoreWorld, GameType newMode) {
        return hardcoreWorld && newMode == GameType.CREATIVE;
    }

    public static synchronized EligibilityStore store() {
        if (store == null) store = new EligibilityStore(file());
        return store;
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerHardcore::onDeath);
        gameBus.addListener(ServerHardcore::onGameMode);
        // Players joining later get the shared unlock too (D-093).
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && store().anyUnlocked() && !store().isEligible(p.getUUID().toString())) {
                PacketHelper.send(p, new Payloads.HardcoreShared(store().firstUnlocker()));
            }
        });
    }

    /** Eligible: unlocked by this player, or by anyone on this server/installation ("one unlocks it, all get it"). */
    public static boolean eligible(ServerPlayer p) {
        return store().isEligible(p.getUUID().toString()) || store().anyUnlocked();
    }

    private static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof EnderDragon dragon) || !(dragon.level() instanceof ServerLevel level)) return;
        if (level.dimension() != Level.END) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(dragon) <= FIGHT_RADIUS) onDragonDefeated(p);
        }
    }

    /** Judges one player who took part in a Dragon kill. Public for GameTests. */
    public static HardcoreRules.Verdict onDragonDefeated(ServerPlayer p) {
        return onDragonDefeatedAs(p, p.gameMode.getGameModeForPlayer().isSurvival(), p.level().getLevelData().isHardcore());
    }

    public static HardcoreRules.Verdict onDragonDefeatedAs(ServerPlayer p, boolean survival, boolean hardcoreWorld) {
        ProgressionData d = ServerProgression.data(p);
        HardcoreRules.Verdict v = HardcoreRules.judge(d, survival, hardcoreWorld, eligible(p));
        switch (v) {
            case QUALIFIED -> {
                d.hardcoreOffer = true;
                PacketHelper.send(p, new Payloads.DivineScene("credits_win"));
                JjkMod.LOGGER.info("{} qualified for Hardcore (Dragon defeated as the God of Jujutsu)", p.getGameProfile().name());
                ServerProgression.sync(p);
            }
            case NOT_GOD, NOT_EQUIPPED, ADMIN_ASSISTED -> {
                // Only players who are playing Jujutsu VR at all get the "we shall wait" ending; it never mentions Hardcore.
                if (!d.owned.isEmpty()) PacketHelper.send(p, new Payloads.DivineScene("credits_wait"));
            }
            default -> { }
        }
        return v;
    }

    /** "All right. I will unlock it." */
    public static boolean accept(ServerPlayer p) {
        ProgressionData d = ServerProgression.data(p);
        if (!d.hardcoreOffer) return false;
        if (!store().grant(p.getUUID().toString(), p.getGameProfile().name(), System.currentTimeMillis())) {
            p.displayClientMessage(Component.translatable("jjkmod.hardcore.save_failed"), false);
            return false;
        }
        d.hardcoreOffer = false;
        JjkMod.LOGGER.info("{} unlocked Hardcore", p.getGameProfile().name());
        ServerAdvancements.fire(p, "a_new_beginning"); // only reachable legitimately (a Dragon win as the God)
        p.displayClientMessage(Component.translatable("jjkmod.hardcore.unlocked"), false);
        PacketHelper.send(p, new Payloads.DivineScene("hardcore_ok"));
        // Everyone gets it (D-093): tell every player online so their own game records it too.
        for (ServerPlayer other : p.level().getServer().getPlayerList().getPlayers()) {
            if (other == p) continue;
            other.displayClientMessage(Component.translatable("jjkmod.hardcore.shared", p.getGameProfile().name()), false);
            PacketHelper.send(other, new Payloads.HardcoreShared(p.getGameProfile().name()));
        }
        ServerVoice.play(p, "hardcore_tagline");
        ServerProgression.sync(p);
        return true;
    }

    /** Spec 16: no Creative switch in Hardcore (death's spectator mode stays allowed). */
    private static void onGameMode(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && blocksSwitch(p.level().getLevelData().isHardcore(), e.getNewGameMode())) {
            e.setCanceled(true);
            p.displayClientMessage(Component.translatable("jjkmod.hardcore.no_creative"), false);
            JjkMod.LOGGER.warn("[AUDIT] Blocked a switch to Creative for {} in a Hardcore world", p.getGameProfile().name());
        }
    }
}
