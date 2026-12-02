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

    /** Records the unlock. Returns false if it couldn't be saved. */
    public boolean grant(String uuid, String name, long epochMs) {
        if (readOnly) return false;
        Entry e = new Entry();
        e.name = name;
        e.unlockedAtEpochMs = epochMs;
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
