package com.jjkmod.core.spin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/**
 * Versioned (de)serialization of {@link ProgressionData}. Migrations run on the raw JSON before binding, so old
 * saves load into the current schema; {@link #sanitize} repairs anything missing or out of range.
 */
public final class ProgressionJson {
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private ProgressionJson() {}

    public static String toJson(ProgressionData d) {
        return GSON.toJson(d);
    }

    /**
     * Blank input yields a fresh profile. Malformed or too-new data throws {@link CorruptProgressionException} so the
     * caller can keep the original bytes instead of silently replacing a player's collection.
     */
    public static ProgressionData fromJson(String json) {
        if (json == null || json.isBlank()) return new ProgressionData();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            migrate(o);
            ProgressionData d = GSON.fromJson(o, ProgressionData.class);
            return sanitize(d == null ? new ProgressionData() : d);
        } catch (JsonParseException | IllegalStateException e) {
            throw new CorruptProgressionException("Unreadable progression data", e);
        }
    }

    /** Upgrades older schemas in place. Version 0 means "no version field" (never written by a release). */
    static void migrate(JsonObject o) {
        int v = o.has("schemaVersion") ? o.get("schemaVersion").getAsInt() : 0;
        if (v > ProgressionData.SCHEMA_VERSION) {
            throw new CorruptProgressionException("Progression schema " + v + " is newer than this mod supports ("
                    + ProgressionData.SCHEMA_VERSION + ")", null);
        }
        // One step at a time, so any old save reaches the current schema.
        if (v < 1) {
            v = 1; // v0 -> v1: nothing to transform (pre-release data without a version field)
        }
        if (v < 2) {
            // v1 -> v2: universal techniques. Existing players have learned nothing yet.
            if (!o.has("learned")) o.add("learned", new com.google.gson.JsonArray());
            if (!o.has("creativeLearned")) o.add("creativeLearned", new com.google.gson.JsonArray());
            if (!o.has("cooldowns")) o.add("cooldowns", new JsonObject());
            if (!o.has("trainingRewarded")) o.add("trainingRewarded", new com.google.gson.JsonArray());
            v = 2;
        }
        if (v < 3) {
            // v2 -> v3: abilities/forms/restriction. New fields default to "none"; nothing to transform.
            v = 3;
        }
        if (v < 4) {
            // v3 -> v4: Heavenly Restriction is now unlocked by a scroll. Anyone already restricted keeps it.
            boolean wasRestricted = o.has("restricted") && o.get("restricted").getAsBoolean();
            if (!o.has("restrictionUnlocked")) o.addProperty("restrictionUnlocked", wasRestricted);
            v = 4;
        }
        if (v < 5) {
            v = 5; // v4 -> v5: vessel timers default to 0 (none pending)
        }
        if (v < 6) {
            if (!o.has("missionReadyAt")) o.add("missionReadyAt", new JsonObject());
            v = 6; // v5 -> v6: no ritual history, no active mission
        }
        if (v < 7) {
            v = 7; // v6 -> v7: no guaranteed spin pending
        }
        if (v < 8) {
            // v7 -> v8: Creative vessels used to count as 20 fingers (so the next finger overloaded); they now count
            // from 1. Existing Creative vessels restart the test count at 1.
            v = 8;
        }
        if (v < 9) {
            v = 9; // v8 -> v9: nobody has ascended yet
        }
        if (v < 10) {
            v = 10; // v9 -> v10: no admin assistance recorded, no pending offer
        }
        if (v < 11) {
            v = 11; // v10 -> v11: no off-hand channel yet
        }
        if (v < 12) {
            v = 12; // v11 -> v12: no Binding Vows known or sworn yet
        }
        o.addProperty("schemaVersion", v);
    }

    public static ProgressionData sanitize(ProgressionData d) {
        if (d.owned == null) d.owned = new LinkedHashSet<>();
        if (d.creativeOwned == null) d.creativeOwned = new LinkedHashSet<>();
        if (d.duplicates == null) d.duplicates = new LinkedHashMap<>();
        if (d.learned == null) d.learned = new LinkedHashSet<>();
        if (d.creativeLearned == null) d.creativeLearned = new LinkedHashSet<>();
        if (d.cooldowns == null) d.cooldowns = new LinkedHashMap<>();
        if (d.trainingRewarded == null) d.trainingRewarded = new LinkedHashSet<>();
        if (d.missionReadyAt == null) d.missionReadyAt = new LinkedHashMap<>();
        // Binding Vows (v12): drop unknown ids, keep at most the allowed number sworn, no negative lock.
        if (d.vowsKnown == null) d.vowsKnown = new LinkedHashSet<>();
        if (d.vows == null) d.vows = new LinkedHashSet<>();
        if (d.creativeVows == null) d.creativeVows = new LinkedHashSet<>();
        if (d.vowSince == null) d.vowSince = new LinkedHashMap<>();
        java.util.function.Predicate<String> badVow = id -> id == null || com.jjkmod.core.vow.VowRules.Vow.byId(id).isEmpty();
        d.vowsKnown.removeIf(badVow);
        d.vows.removeIf(id -> badVow.test(id) || !d.vowsKnown.contains(id));
        d.creativeVows.removeIf(badVow);
        while (d.vows.size() > com.jjkmod.core.vow.VowRules.MAX_ACTIVE) d.vows.remove(d.vows.iterator().next());
        while (d.creativeVows.size() > com.jjkmod.core.vow.VowRules.MAX_ACTIVE) d.creativeVows.remove(d.creativeVows.iterator().next());
        d.vowSince.keySet().removeIf(id -> id == null || !d.vows.contains(id));
        d.vowSince.values().removeIf(java.util.Objects::isNull);
        if (d.vowLockUntil < 0) d.vowLockUntil = 0;
        d.missionReadyAt.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        if (d.mission != null && (d.mission.grade == null || d.mission.dimension == null
                || com.jjkmod.core.mission.Missions.Grade.byId(d.mission.grade).isEmpty())) d.mission = null;
        if (d.guaranteedSpin != null && d.guaranteedSpin.isBlank()) d.guaranteedSpin = null;
        d.mahoragaRejections = Math.max(0, d.mahoragaRejections);
        d.mahoragaBonus = Math.max(0, Math.min(100, d.mahoragaBonus));
        d.learned.remove(null);
        d.creativeLearned.remove(null);
        d.trainingRewarded.remove(null);
        d.cooldowns.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null);
        d.fingers = Math.max(0, Math.min(20, d.fingers));
        d.creativeFingers = Math.max(0, Math.min(20, d.creativeFingers));
        if (d.ascension != null && !d.ascension.equals("divine") && !d.ascension.equals("mortal")) d.ascension = null;
        d.owned.remove(null);
        d.creativeOwned.remove(null);
        if (d.equipped != null && !d.owned.contains(d.equipped)) d.equipped = null;
        d.pity = Math.max(0, d.pity);
        d.creativePity = Math.max(0, d.creativePity);
        d.spins = Math.max(0, d.spins);
        d.creativeSpins = Math.max(0, d.creativeSpins);
        if (Double.isNaN(d.earnedCapacity) || d.earnedCapacity < 0) d.earnedCapacity = 0;
        if (Double.isNaN(d.energy) || d.energy < 0) d.energy = 0;
        d.schemaVersion = ProgressionData.SCHEMA_VERSION;
        return d;
    }

    /** Thrown for data that cannot be loaded safely; callers must not overwrite the original. */
    public static final class CorruptProgressionException extends RuntimeException {
        public CorruptProgressionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
