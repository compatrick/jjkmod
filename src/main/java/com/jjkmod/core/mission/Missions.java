package com.jjkmod.core.mission;

import com.jjkmod.core.energy.CursedEnergy;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.Rng;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Mission boards (spec 17). One active mission per player, tracked server-side in {@link ProgressionData#mission}.
 * The encounter only spawns when its owner reaches the site, so no curse or boss appears on an unsuspecting player.
 * Numbers are proposed tuning (D-061).
 */
public final class Missions {
    private Missions() {}

    /** Mission grades, weakest first. {@code curseGrade} 0 means Disaster Curses. */
    public enum Grade {
        GRADE_4("grade_4", "eliminate", 5, 4, 0, 100, 3),
        GRADE_3("grade_3", "investigate", 4, 3, 0, 200, 5),
        GRADE_2("grade_2", "rescue", 3, 2, 2, 300, 8),
        GRADE_1("grade_1", "eliminate_powerful", 1, 1, 0, 500, 12),
        SPECIAL("special", "disaster", 1, 0, 0, 1000, 20),
        CALAMITY("calamity", "calamity", 2, 0, 0, 1500, 40);

        public final String id;
        public final String kind;
        public final int enemies;
        public final int curseGrade;
        public final int villagers;
        public final double capacity;
        public final int cooldownMinutes;

        Grade(String id, String kind, int enemies, int curseGrade, int villagers, double capacity, int cooldownMinutes) {
            this.id = id;
            this.kind = kind;
            this.enemies = enemies;
            this.curseGrade = curseGrade;
            this.villagers = villagers;
            this.capacity = capacity;
            this.cooldownMinutes = cooldownMinutes;
        }

        public long cooldownTicks() { return cooldownMinutes * 60L * 20L; }

        public static Optional<Grade> byId(String id) {
            for (Grade g : values()) if (g.id.equals(id)) return Optional.of(g);
            return Optional.empty();
        }
    }

    /** Persisted active mission (plain fields for Gson). */
    public static final class State {
        public String grade;
        public String dimension;
        public int x, y, z;
        public int remaining;
        public int villagersAlive;
        public boolean spawned;
        public long startedAt;

        public State copy() {
            State s = new State();
            s.grade = grade; s.dimension = dimension; s.x = x; s.y = y; s.z = z;
            s.remaining = remaining; s.villagersAlive = villagersAlive; s.spawned = spawned; s.startedAt = startedAt;
            return s;
        }

        public Grade gradeEnum() { return Grade.byId(grade).orElse(Grade.GRADE_4); }
    }

    public static final int SITE_MIN_DISTANCE = 60;
    public static final int SITE_MAX_DISTANCE = 120;
    /** The encounter appears when the owner gets this close to the site. */
    public static final int TRIGGER_RADIUS = 24;

    public enum Accept { OK, BUSY, COOLDOWN, UNKNOWN, DISABLED }

    public static long readyAt(ProgressionData d, Grade g) {
        return d.missionReadyAt.getOrDefault(g.id, 0L);
    }

    public static Accept accept(ProgressionData d, String gradeId, long now, String dimension, int x, int y, int z) {
        Optional<Grade> g = Grade.byId(gradeId);
        if (g.isEmpty()) return Accept.UNKNOWN;
        if (d.mission != null) return Accept.BUSY;
        if (now < readyAt(d, g.get())) return Accept.COOLDOWN;
        State s = new State();
        s.grade = g.get().id;
        s.dimension = dimension;
        s.x = x; s.y = y; s.z = z;
        s.remaining = g.get().enemies;
        s.villagersAlive = g.get().villagers;
        s.startedAt = now;
        d.mission = s;
        return Accept.OK;
    }

    /** Whether the owner at (px, pz) in {@code dimension} should now trigger the encounter. */
    public static boolean shouldSpawn(ProgressionData d, String dimension, double px, double pz) {
        State s = d.mission;
        if (s == null || s.spawned || !s.dimension.equals(dimension)) return false;
        double dx = px - s.x, dz = pz - s.z;
        return dx * dx + dz * dz <= (double) TRIGGER_RADIUS * TRIGGER_RADIUS;
    }

    public enum Progress { NONE, PROGRESS, COMPLETE, FAILED }

    public static Progress onEnemyDefeated(ProgressionData d) {
        State s = d.mission;
        if (s == null || !s.spawned) return Progress.NONE;
        s.remaining = Math.max(0, s.remaining - 1);
        return s.remaining == 0 ? Progress.COMPLETE : Progress.PROGRESS;
    }

    public static Progress onVillagerLost(ProgressionData d) {
        State s = d.mission;
        if (s == null || !s.spawned || s.villagersAlive <= 0) return Progress.NONE;
        s.villagersAlive--;
        return s.villagersAlive == 0 ? Progress.FAILED : Progress.PROGRESS;
    }

    /** The owner left (logout/dimension change): the encounter is cleaned up and re-spawns on their return. */
    public static void resetEncounter(ProgressionData d) {
        State s = d.mission;
        if (s == null) return;
        Grade g = s.gradeEnum();
        s.spawned = false;
        s.remaining = g.enemies;
        s.villagersAlive = g.villagers;
    }

    /** Finishes the mission: capacity reward and cooldown. Returns the item rewards (tokens) to hand out. */
    public static List<String> complete(ProgressionData d, long now, Rng rng) {
        State s = d.mission;
        if (s == null) return List.of();
        Grade g = s.gradeEnum();
        d.mission = null;
        d.missionReadyAt.put(g.id, now + g.cooldownTicks());
        d.missionsCompleted++;
        CursedEnergy.addEarnedCapacity(d, g.capacity);
        return itemRewards(g, rng);
    }

    /** Cancelled or failed: no reward, no cooldown (cancelling just to re-roll the site gains nothing). */
    public static void cancel(ProgressionData d) {
        d.mission = null;
    }

    /** Reward tokens: common_scroll, rare_scroll, cursed_weapon, finger, inverted_spear, supplies. */
    public static List<String> itemRewards(Grade g, Rng rng) {
        List<String> out = new ArrayList<>();
        switch (g) {
            case GRADE_4 -> out.add("supplies");
            case GRADE_3 -> {
                out.add("supplies");
                if (rng.nextDouble() < 0.5) out.add("common_scroll");
            }
            case GRADE_2 -> {
                out.add("common_scroll");
                if (rng.nextDouble() < 0.25) out.add("rare_scroll");
            }
            case GRADE_1 -> {
                if (rng.nextDouble() < 0.5) out.add("rare_scroll");
                if (rng.nextDouble() < 0.25) out.add("cursed_weapon");
                if (rng.nextDouble() < 0.25) out.add("finger");
            }
            case SPECIAL -> {
                out.add("finger");
                out.add("rare_scroll");
                if (rng.nextDouble() < 0.5) out.add("cursed_weapon");
            }
            case CALAMITY -> {
                out.add("finger");
                out.add("finger");
                out.add("cursed_weapon");
                if (rng.nextDouble() < 0.25) out.add("inverted_spear");
            }
        }
        return out;
    }
}
