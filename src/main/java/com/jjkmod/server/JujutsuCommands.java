package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.spin.ProgressionData;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Collection;

/**
 * {@code /jujutsu} admin commands. Gamemaster permission required; every change is written to the server log
 * (spec section 20: "Restrict administrative commands, audit overrides").
 */
public final class JujutsuCommands {
    private JujutsuCommands() {}

    public static void onRegister(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("jujutsu")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("progression")
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> get(c.getSource(), EntityArgument.getPlayers(c, "targets")))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> reset(c.getSource(), EntityArgument.getPlayers(c, "targets"))))))
                .then(Commands.literal("vessel")
                        // Spec 5: /jujutsu vessel chance <0-100> | get | reset (world/server override, audit-logged).
                        .then(Commands.literal("chance")
                                .then(Commands.argument("percent", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 100))
                                        .executes(c -> setChance(c.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "percent"))))
                                .then(Commands.literal("default").executes(c -> setChance(c.getSource(), null))))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> vesselGet(c.getSource(), EntityArgument.getPlayers(c, "targets")))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> vesselReset(c.getSource(), EntityArgument.getPlayers(c, "targets"))))))
                .then(Commands.literal("energy")
                        .then(Commands.literal("fill")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> fill(c.getSource(), EntityArgument.getPlayers(c, "targets")))))));
    }

    private static int get(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.progression",
                    p.getDisplayName(), d.owned.size(), String.valueOf(d.equipped), d.pity, d.spins,
                    (int) d.energy, (int) ServerProgression.SERVICE.maxEnergy(d, p.isCreative())), false);
        }
        return players.size();
    }

    private static int reset(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            JjkMod.LOGGER.warn("[AUDIT] {} reset Jujutsu progression of {} (had {} innates, {} spins)",
                    src.getTextName(), p.getGameProfile().name(), d.owned.size(), d.spins);
            p.setData(com.jjkmod.registry.ModAttachments.PROGRESSION, new ProgressionData());
            ServerProgression.sync(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.reset", p.getDisplayName()), true);
        }
        return players.size();
    }

    private static int setChance(CommandSourceStack src, Integer percent) {
        ServerVessel.setChanceOverride(src.getServer(), percent);
        JjkMod.LOGGER.warn("[AUDIT] {} set the Vessel acceptance chance to {}", src.getTextName(), percent == null ? "default" : percent + "%");
        src.sendSuccess(() -> Component.translatable("jjkmod.command.vessel_chance", percent == null ? "default (50%)" : percent + "%"), true);
        return 1;
    }

    private static int vesselGet(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.vessel_get", p.getDisplayName(),
                    d.owned.contains(com.jjkmod.core.vessel.VesselRules.VESSEL), d.fingers), false);
        }
        return players.size();
    }

    private static int vesselReset(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            JjkMod.LOGGER.warn("[AUDIT] {} reset Sukuna's Vessel of {} (had {} fingers)", src.getTextName(), p.getGameProfile().name(), d.fingers);
            d.owned.remove(com.jjkmod.core.vessel.VesselRules.VESSEL);
            if (com.jjkmod.core.vessel.VesselRules.VESSEL.equals(d.equipped)) d.equipped = d.owned.stream().findFirst().orElse(null);
            d.fingers = 0;
            d.rejectionUntil = 0;
            d.overloadUntil = 0;
            if ("sukuna".equals(d.form) || "heian".equals(d.form)) d.form = null;
            ServerAbilities.applyStats(p, true);
            ServerProgression.sync(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.vessel_reset", p.getDisplayName()), true);
        }
        return players.size();
    }

    private static int fill(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            d.energy = ServerProgression.SERVICE.maxEnergy(d, p.isCreative());
            JjkMod.LOGGER.info("[AUDIT] {} refilled cursed energy of {}", src.getTextName(), p.getGameProfile().name());
            ServerProgression.sync(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.filled", p.getDisplayName()), true);
        }
        return players.size();
    }
}
