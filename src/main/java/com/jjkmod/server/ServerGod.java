package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.divine.GodRules;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.network.Payloads;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * God of Jujutsu (spec 9): the legitimate unlock the moment the last requirement is met (checked every 2 s, so it
 * fires whatever completed it: a spin, a ritual, a scroll, a finger), the 21st-finger Ascension, and the Fox Charm.
 */
public final class ServerGod {
    private ServerGod() {}

    public static final String FOX = "jjkmod:fox_spirit";

    public static void register(IEventBus gameBus) {
        gameBus.addListener(ServerGod::onPlayerTick);
    }

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 40 != 7) return;
        checkUnlock(p);
    }

    /** Grants God when everything else is legitimately complete. Returns true when it just happened. */
    public static boolean checkUnlock(ServerPlayer p) {
        return checkUnlockAs(p, p.isCreative());
    }

    /** Explicit-mode variant (GameTests: mock players are always Creative). */
    public static boolean checkUnlockAs(ServerPlayer p, boolean creative) {
        ProgressionData d = ServerProgression.data(p);
        if (creative) {
            // Creative test progress (user request): completing it awakens a temporary Creative God, lost on leaving.
            if (!GodRules.checkCreativeUnlock(d, InnateRoster.defaults(), TechniqueRoster.defaults())) return false;
            d.creativeEquipped = GodRules.GOD;
            PacketHelper.send(p, new Payloads.DivineScene("awaken"));
            p.displayClientMessage(Component.translatable("jjkmod.god.unlocked_creative"), false);
            JjkMod.LOGGER.info("{} completed God of Jujutsu progress in Creative (test only)", p.getGameProfile().name());
            ServerProgression.sync(p);
            return true;
        }
        if (!GodRules.checkUnlock(d, InnateRoster.defaults(), TechniqueRoster.defaults())) return false;
        // Permanent legitimate access; the original skin stays until a deliberate transformation.
        PacketHelper.send(p, new Payloads.DivineScene("awaken_legit"));
        ServerVoice.play(p, "divine_awaken");
        p.level().playSound(null, p.blockPosition(), com.jjkmod.registry.ModSounds.GOD_AWAKENS.get(), SoundSource.PLAYERS, 1f, 0.5f);
        p.displayClientMessage(Component.translatable("jjkmod.god.unlocked"), false);
        JjkMod.LOGGER.info("{} legitimately awakened the God of Jujutsu", p.getGameProfile().name());
        ServerProgression.sync(p);
        return true;
    }

    /** A finger while God is equipped at 20 fingers: Divine or Mortal Ascension. Returns false if not applicable. */
    public static boolean tryAscend(ServerPlayer p, com.jjkmod.core.energy.CursedEnergy.Mode mode, int fingersEaten) {
        ProgressionData d = ServerProgression.data(p);
        boolean creative = mode == com.jjkmod.core.energy.CursedEnergy.Mode.CREATIVE;
        boolean godEquipped = ServerAbilities.SERVICE.godEquipped(d, creative);
        boolean legit = d.owned.contains(GodRules.GOD) && GodRules.GOD.equals(d.equipped);
        GodRules.Ascension a = GodRules.onFinger(d, mode, godEquipped, legit, fingersEaten);
        switch (a) {
            case NONE -> {
                return false;
            }
            case DIVINE -> {
                PacketHelper.send(p, new Payloads.DivineScene("ascension"));
                JjkMod.LOGGER.info("{} reached Divine Ascension", p.getGameProfile().name());
                // Spec 9: switch to Creative only when the server explicitly permits this progression mechanic.
                if (ServerSettings.divineAscensionCreative() && !p.level().getLevelData().isHardcore()) {
                    p.setGameMode(GameType.CREATIVE);
                    JjkMod.LOGGER.warn("[AUDIT] {} entered Creative through Divine Ascension (server setting)", p.getGameProfile().name());
                } else {
                    p.displayClientMessage(Component.translatable("jjkmod.god.ascension_no_creative"), false);
                }
            }
            case DIVINE_TEST -> {
                PacketHelper.send(p, new Payloads.DivineScene("ascension_test"));
            }
            case MORTAL -> {
                PacketHelper.send(p, new Payloads.DivineScene("mortal"));
                JjkMod.LOGGER.info("{} reached Mortal Ascension (Hardcore)", p.getGameProfile().name());
            }
            case ALREADY -> {
                PacketHelper.send(p, new Payloads.DivineScene(GodRules.mortal(d) ? "mortal" : "ascension"));
                p.displayClientMessage(Component.translatable("jjkmod.god.already_ascended"), true);
            }
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.8f, 0.7f);
        ServerAbilities.applyStats(p, true);
        ServerProgression.sync(p);
        return true;
    }

    /** Fox Charm: unlocks Fox Spirit permanently. Returns true if the charm was used up. */
    public static boolean useFoxCharm(ServerPlayer p) {
        return useFoxCharmAs(p, p.isCreative());
    }

    /** Explicit-mode variant (GameTests: mock players are always Creative). */
    public static boolean useFoxCharmAs(ServerPlayer p, boolean creative) {
        ProgressionData d = ServerProgression.data(p);
        if (d.owned.contains(FOX)) {
            p.displayClientMessage(Component.translatable("jjkmod.fox.charm_owned"), true);
            return false;
        }
        if (creative) {
            p.displayClientMessage(Component.translatable("jjkmod.fox.charm_creative"), true);
            return false;
        }
        d.owned.add(FOX);
        if (d.equipped == null) d.equipped = FOX;
        p.level().playSound(null, p.blockPosition(), SoundEvents.FOX_AMBIENT, SoundSource.PLAYERS, 1f, 1.2f);
        p.displayClientMessage(Component.translatable("jjkmod.fox.charm_unlocked"), false);
        JjkMod.LOGGER.info("{} unlocked Fox Spirit with a Fox Charm", p.getGameProfile().name());
        ServerProgression.sync(p);
        checkUnlock(p);
        return true;
    }
}
