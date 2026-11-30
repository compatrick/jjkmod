package com.jjkmod.core.training;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.List;

/**
 * The player's legitimate state saved when entering training, restored exactly on leaving (spec 2.1: "Returning from
 * training restores the player's legitimate state and location"). Persisted so a crash or disconnect mid-session
 * still returns the player correctly.
 */
public final class ReturnSnapshot {
    private static final Gson GSON = new Gson();

    public String dimension;
    public double x, y, z;
    public float yRot, xRot;
    public float health;
    public int food;
    public float saturation;
    public int air;
    public int fireTicks;
    public List<Effect> effects = new ArrayList<>();

    public static final class Effect {
        public String id;
        public int duration;
        public int amplifier;
        public boolean ambient;
        public boolean visible;

        public Effect() {}

        public Effect(String id, int duration, int amplifier, boolean ambient, boolean visible) {
            this.id = id;
            this.duration = duration;
            this.amplifier = amplifier;
            this.ambient = ambient;
            this.visible = visible;
        }
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** Returns null for blank or unreadable data. */
    public static ReturnSnapshot fromJson(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            ReturnSnapshot s = GSON.fromJson(json, ReturnSnapshot.class);
            if (s == null || s.dimension == null) return null;
            if (s.effects == null) s.effects = new ArrayList<>();
            return s;
        } catch (JsonParseException e) {
            return null;
        }
    }
}
