package com.jjkmod.core.hardcore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Hardcore eligibility, persisted separately from any world (spec 16: "Persist eligibility separately from world
 * progression"; "Keep Hardcore unlock after death"). One JSON file in the game directory, keyed by player UUID, so
 * it survives world deletion and a Hardcore death. Unreadable files are never overwritten.
 */
public final class EligibilityStore {
    public static final int SCHEMA_VERSION = 1;

    /** Plain fields for Gson. */
    static final class Data {
        int schemaVersion = SCHEMA_VERSION;
        Map<String, Entry> players = new LinkedHashMap<>();
    }

    static final class Entry {
        String name;
        long unlockedAtEpochMs;
        /** Set when this player got Hardcore because someone else unlocked it on a server they played on. */
        String sharedBy;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private Data data;
    private boolean readOnly;

    public EligibilityStore(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        data = new Data();
        if (!Files.exists(file)) return;
        try {
            Data d = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Data.class);
            if (d != null && d.players != null) data = d;
        } catch (IOException | RuntimeException e) {
            readOnly = true; // corrupt: keep the original, never overwrite it
        }
    }

    public boolean isEligible(String uuid) {
        return uuid != null && data.players.containsKey(uuid);
    }

    /** True once anyone at all has unlocked Hardcore here ("one unlocks it, all get it", creator decision D-093). */
    public boolean anyUnlocked() {
        return data.players.values().stream().anyMatch(e -> e.sharedBy == null);
    }

    /** The name of the first player who unlocked Hardcore here by themselves, or null. */
    public String firstUnlocker() {
        return data.players.values().stream().filter(e -> e.sharedBy == null)
                .min(java.util.Comparator.comparingLong(e -> e.unlockedAtEpochMs)).map(e -> e.name).orElse(null);
    }

    /** Who shared this player's unlock with them (null if they earned it themselves or aren't eligible). */
    public String sharedBy(String uuid) {
        Entry e = uuid == null ? null : data.players.get(uuid);
        return e == null ? null : e.sharedBy;
    }

    /** Records the unlock. Returns false if it couldn't be saved. */
    public boolean grant(String uuid, String name, long epochMs) {
        return grant(uuid, name, epochMs, null);
    }

    /** Records an unlock shared by {@code sharedBy}. An earned unlock is never downgraded to a shared one. */
    public boolean grant(String uuid, String name, long epochMs, String sharedBy) {
        if (readOnly) return false;
        Entry old = data.players.get(uuid);
        if (old != null && (sharedBy != null || old.sharedBy == null)) return true; // already eligible
        Entry e = new Entry();
        e.name = name;
        e.unlockedAtEpochMs = epochMs;
        e.sharedBy = sharedBy;
        data.players.put(uuid, e);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    public boolean readOnly() {
        return readOnly;
    }
}
