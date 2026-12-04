package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.spin.ProgressionData;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
                .then(Commands.literal("spinner")
                        // Admin override: the next spin lands on this innate (one use, audit-logged).
                        .then(Commands.literal("guarantee")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .then(Commands.argument("innate", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                                .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                                        ServerProgression.SERVICE.roster().all().stream()
                                                                .filter(com.jjkmod.core.innate.Innate::spinnable)
                                                                .map(com.jjkmod.core.innate.Innate::id), b))
                                                .executes(c -> guarantee(c.getSource(), EntityArgument.getPlayers(c, "targets"),
                                                        com.mojang.brigadier.arguments.StringArgumentType.getString(c, "innate").trim())))))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> guarantee(c.getSource(), EntityArgument.getPlayers(c, "targets"), null))))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> {
                                            for (ServerPlayer p : EntityArgument.getPlayers(c, "targets")) {
                                                String g = ServerProgression.data(p).guaranteedSpin;
                                                c.getSource().sendSuccess(() -> Component.translatable("jjkmod.command.spinner_get",
                                                        p.getDisplayName(), g == null ? "-" : g), false);
                                            }
                                            return 1;
                                        }))))
                .then(Commands.literal("mahoraga")
                        // Spec 6: /jujutsu mahoraga chance <0-100>|default, creative_chance, get, reset (audit-logged).
                        .then(Commands.literal("chance")
                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                        .executes(c -> mahoragaChance(c.getSource(), IntegerArgumentType.getInteger(c, "percent"), false)))
                                .then(Commands.literal("default").executes(c -> mahoragaChance(c.getSource(), null, false))))
                        .then(Commands.literal("creative_chance")
                                .then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
                                        .executes(c -> mahoragaChance(c.getSource(), IntegerArgumentType.getInteger(c, "percent"), true))))
                        .then(Commands.literal("get")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> mahoragaGet(c.getSource(), EntityArgument.getPlayers(c, "targets")))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> mahoragaReset(c.getSource(), EntityArgument.getPlayers(c, "targets"))))))
                .then(Commands.literal("purple")
                        .then(Commands.literal("creative_radius")
                                .then(Commands.argument("blocks", IntegerArgumentType.integer(1, com.jjkmod.core.challenge.Purple200.MAX_CREATIVE_RADIUS))
                                        .executes(c -> setting(c.getSource(), "purpleCreativeRadius", IntegerArgumentType.getInteger(c, "blocks")))))
                        .then(Commands.literal("terrain")
                                .then(Commands.argument("enabled", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                        .executes(c -> setting(c.getSource(), "purpleTerrain", com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("blocks_per_tick")
                                .then(Commands.argument("blocks", IntegerArgumentType.integer(1000, 1_000_000))
                                        .executes(c -> setting(c.getSource(), "purpleBlocksPerTick", IntegerArgumentType.getInteger(c, "blocks")))))
                        .then(Commands.literal("millis_per_tick")
                                .then(Commands.argument("millis", IntegerArgumentType.integer(1, 40))
                                        .executes(c -> setting(c.getSource(), "purpleMillisPerTick", IntegerArgumentType.getInteger(c, "millis"))))))
                .then(Commands.literal("god")
                        // Spec 9: Divine Ascension may switch to Creative only when the server explicitly permits it.
                        .then(Commands.literal("ascension_creative")
                                .then(Commands.argument("enabled", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                        .executes(c -> setting(c.getSource(), "divineAscensionCreative", com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "enabled"))))))
                .then(Commands.literal("missions")
                        .then(Commands.literal("enabled")
                                .then(Commands.argument("enabled", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                        .executes(c -> setting(c.getSource(), "missionsEnabled", com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "enabled")))))
                        .then(Commands.literal("cancel")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> each(c.getSource(), EntityArgument.getPlayers(c, "targets"), "cancelled the mission of", ServerMissions::cancel)))))
                .then(Commands.literal("challenge")
                        .then(Commands.literal("end")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> each(c.getSource(), EntityArgument.getPlayers(c, "targets"), "ended the challenges of", p -> {
                                            ServerToji.abort(p, "admin");
                                            ServerMahoraga.end(p, false);
                                            ServerPurple.cancel(p);
                                            ServerDomains.endAll(p, "admin");
                                        })))))
                .then(Commands.literal("structure")
                        // Places a blueprint at your feet (testing and building; worldgen places them naturally).
                        .then(Commands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(com.jjkmod.core.world.Blueprints.KINDS, b))
                                .executes(c -> placeStructure(c.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "kind")))))
                .then(Commands.literal("energy")
                        .then(Commands.literal("fill")
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(c -> fill(c.getSource(), EntityArgument.getPlayers(c, "targets")))))));
    }

    private static int guarantee(CommandSourceStack src, Collection<ServerPlayer> players, String innate) {
        if (innate != null && !innate.contains(":")) innate = "jjkmod:" + innate; // allow "limitless"
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            if (innate == null) {
                d.guaranteedSpin = null;
            } else {
                var r = ServerProgression.SERVICE.guaranteeNextSpin(d, innate);
                if (r != com.jjkmod.core.spin.ProgressionService.GuaranteeResult.OK) {
                    src.sendFailure(Component.translatable("jjkmod.command.spinner_" + r.name().toLowerCase(), innate));
                    return 0;
                }
            }
            JjkMod.LOGGER.warn("[AUDIT] {} set the next spin of {} to {}", src.getTextName(), p.getGameProfile().name(),
                    innate == null ? "random" : innate);
            final String shown = innate;
            src.sendSuccess(() -> shown == null
                    ? Component.translatable("jjkmod.command.spinner_cleared", p.getDisplayName())
                    : Component.translatable("jjkmod.command.spinner_guaranteed", p.getDisplayName(), shown), true);
        }
        return players.size();
    }

    private static int mahoragaChance(CommandSourceStack src, Integer percent, boolean creative) {
        if (creative) ServerMahoraga.setCreativeChance(src.getServer(), percent);
        else ServerMahoraga.setChance(src.getServer(), percent);
        JjkMod.LOGGER.warn("[AUDIT] {} set the Mahoraga {}chance to {}", src.getTextName(), creative ? "Creative test " : "", percent == null ? "default" : percent + "%");
        src.sendSuccess(() -> Component.translatable("jjkmod.command.mahoraga_chance", percent == null ? "default" : percent + "%"), true);
        return 1;
    }

    private static int mahoragaGet(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            src.sendSuccess(() -> Component.translatable("jjkmod.command.mahoraga_get", p.getDisplayName(),
                    d.owned.contains(com.jjkmod.core.challenge.MahoragaRitual.DIVINE_ADAPTATION), d.mahoragaRejections, d.mahoragaBonus), false);
        }
        return players.size();
    }

    private static int mahoragaReset(CommandSourceStack src, Collection<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            ProgressionData d = ServerProgression.data(p);
            JjkMod.LOGGER.warn("[AUDIT] {} reset the Mahoraga ritual state of {}", src.getTextName(), p.getGameProfile().name());
            d.mahoragaRejections = 0;
            d.mahoragaRetryAt = 0;
            d.mahoragaBonus = 0;
            ServerProgression.sync(p);
        }
        src.sendSuccess(() -> Component.translatable("jjkmod.command.done"), true);
        return players.size();
    }

    private static int setting(CommandSourceStack src, String key, Object value) {
        ServerSettings.Values v = ServerSettings.get();
        switch (key) {
            case "purpleCreativeRadius" -> v.purpleCreativeRadius = (Integer) value;
            case "purpleTerrain" -> v.purpleTerrain = (Boolean) value;
            case "purpleBlocksPerTick" -> v.purpleBlocksPerTick = (Integer) value;
            case "purpleMillisPerTick" -> v.purpleMillisPerTick = (Integer) value;
            case "missionsEnabled" -> v.missionsEnabled = (Boolean) value;
            case "divineAscensionCreative" -> v.divineAscensionCreative = (Boolean) value;
            default -> { return 0; }
        }
        ServerSettings.save(src.getServer());
        JjkMod.LOGGER.warn("[AUDIT] {} set {} to {}", src.getTextName(), key, value);
        src.sendSuccess(() -> Component.translatable("jjkmod.command.setting", key, String.valueOf(value)), true);
        return 1;
    }

    private static int each(CommandSourceStack src, Collection<ServerPlayer> players, String what, java.util.function.Consumer<ServerPlayer> action) {
        for (ServerPlayer p : players) {
            JjkMod.LOGGER.warn("[AUDIT] {} {} {}", src.getTextName(), what, p.getGameProfile().name());
            action.accept(p);
        }
        src.sendSuccess(() -> Component.translatable("jjkmod.command.done"), true);
        return players.size();
    }

    private static int placeStructure(CommandSourceStack src, String kind) {
        if (!com.jjkmod.core.world.Blueprints.KINDS.contains(kind)) {
            src.sendFailure(Component.literal("Unknown structure " + kind));
            return 0;
        }
        var level = src.getLevel();
        var g = com.jjkmod.core.world.Blueprints.get(kind);
        var at = net.minecraft.core.BlockPos.containing(src.getPosition()).below(g.groundY);
        var piece = new com.jjkmod.content.world.JjkPiece(kind, at);
        piece.place(level, level.getRandom(), piece.getBoundingBox());
        JjkMod.LOGGER.warn("[AUDIT] {} placed structure {} at {}", src.getTextName(), kind, at);
        src.sendSuccess(() -> Component.translatable("jjkmod.command.structure", kind), true);
        return 1;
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
            d.creativeFingers = 0;
            d.creativeOwned.remove(com.jjkmod.core.vessel.VesselRules.VESSEL);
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
