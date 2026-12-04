package com.jjkmod.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.jjkmod.JjkMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * World/server overrides set by audited admin commands (spec 20), saved as {@code jjkmod_server.json} in the world
 * folder. Null means "use the spec default".
 */
public final class ServerSettings {
    private ServerSettings() {}

    /** Plain fields for Gson. */
    public static final class Values {
        public Integer vesselChance;
        public Integer mahoragaChance;
        /** Creative test slider for luck rituals (spec 19: default 100). */
        public Integer mahoragaCreativeChance;
        public Integer purpleCreativeRadius;
        /** 200% Purple may destroy terrain (spec 20: server-configurable destruction). Default true. */
        public Boolean purpleTerrain;
        /** Blocks removed per tick by a 200% Purple crater (server limit). */
        public Integer purpleBlocksPerTick;
        /** Server-thread time a 200% Purple crater may use per tick, in milliseconds (keeps big blasts lag-free). */
        public Integer purpleMillisPerTick;
        public Boolean missionsEnabled;
        /** Spec 9: Divine Ascension switches to Creative only when the server explicitly permits it. Default false. */
        public Boolean divineAscensionCreative;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Values values = new Values();
    private static Path file;

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerStartedEvent e) -> load(e.getServer()));
    }

    public static Values get() {
        return values;
    }

    public static int mahoragaCreativeChance() { return values.mahoragaCreativeChance == null ? 100 : values.mahoragaCreativeChance; }
    public static int purpleCreativeRadius() { return values.purpleCreativeRadius == null ? 50 : values.purpleCreativeRadius; }
    public static boolean purpleTerrain() { return values.purpleTerrain == null || values.purpleTerrain; }
    public static int purpleMillisPerTick() { return values.purpleMillisPerTick == null ? 10 : values.purpleMillisPerTick; }
    public static int purpleBlocksPerTick() { return values.purpleBlocksPerTick == null ? 60_000 : values.purpleBlocksPerTick; }
    public static boolean missionsEnabled() { return values.missionsEnabled == null || values.missionsEnabled; }
    public static boolean divineAscensionCreative() { return values.divineAscensionCreative != null && values.divineAscensionCreative; }

    private static Path path(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("jjkmod_server.json");
    }

    static void load(MinecraftServer server) {
        file = path(server);
        values = new Values();
        try {
            if (Files.exists(file)) {
                Values v = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Values.class);
                if (v != null) values = v;
            }
        } catch (IOException | RuntimeException ex) {
            JjkMod.LOGGER.warn("Could not read {}: {}", file, ex.toString());
        }
    }

    public static void save(MinecraftServer server) {
        if (file == null) file = path(server);
        try {
            Files.writeString(file, GSON.toJson(values), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            JjkMod.LOGGER.error("Could not save {}", file, ex);
        }
    }
}
