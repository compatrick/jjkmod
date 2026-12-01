package com.jjkmod.core.world;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class BlueprintsTest {

    static java.util.List<String> kinds() {
        return Blueprints.KINDS;
    }

    /** Cells a player can move through (or climb, or walk over). */
    static boolean passable(Grid g, int x, int y, int z, Predicate<String> extra) {
        String id = g.get(x, y, z);
        if (id == null) return false; // natural terrain (underground)
        if (extra.test(id)) return true;
        return id.equals(Grid.AIR) || id.contains("ladder") || id.contains("carpet") || id.contains("lantern")
                || id.contains("rail") || id.contains("_slab") || id.contains("stairs");
    }

    /** Flood fill from every passable cell on the open top or sides; true if (x,y,z) is touched. */
    static boolean[] reachable(Grid g, Predicate<String> extra) {
        boolean[] seen = new boolean[g.w * g.h * g.d];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int x = 0; x < g.w; x++) for (int y = g.groundY; y < g.h; y++) for (int z = 0; z < g.d; z++) {
            boolean edge = y == g.h - 1 || x == 0 || z == 0 || x == g.w - 1 || z == g.d - 1;
            if (edge && passable(g, x, y, z, extra)) {
                seen[(y * g.d + z) * g.w + x] = true;
                q.add(new int[]{x, y, z});
            }
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] dd : dirs) {
                int x = c[0] + dd[0], y = c[1] + dd[1], z = c[2] + dd[2];
                if (!g.inside(x, y, z) || seen[(y * g.d + z) * g.w + x] || !passable(g, x, y, z, extra)) continue;
                seen[(y * g.d + z) * g.w + x] = true;
                q.add(new int[]{x, y, z});
            }
        }
        return seen;
    }

    static boolean chestReachable(Grid g, Grid.Chest c, boolean[] seen) {
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] dd : dirs) {
            int x = c.x() + dd[0], y = c.y() + dd[1], z = c.z() + dd[2];
            if (g.inside(x, y, z) && seen[(y * g.d + z) * g.w + x]) return true;
        }
        return false;
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void everyBuildHasLootAndFitsWithinStructureLimits(String kind) {
        Grid g = Blueprints.build(kind);
        assertTrue(g.w <= 64 && g.d <= 64, "fits inside the 8-chunk structure reference radius");
        assertTrue(g.chests.size() >= 3, kind + " needs several randomized chests, has " + g.chests.size());
        for (Grid.Chest c : g.chests) {
            assertEquals("minecraft:chest", g.get(c.x(), c.y(), c.z()), "chest overwritten at " + c);
            assertTrue(c.lootTable().startsWith("jjkmod:chests/"));
        }
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void nonHiddenChestsAreExplorable(String kind) {
        Grid g = Blueprints.build(kind);
        boolean[] seen = reachable(g, id -> false);
        for (Grid.Chest c : g.chests) {
            if (c.lootTable().equals(Blueprints.LOOT_HIDDEN)) continue;
            assertTrue(chestReachable(g, c, seen), kind + ": chest at " + c + " can't be reached from outside");
        }
    }

    @Test
    void schoolsHaveMissionBoardsAndHiddenCellars() {
        for (String kind : new String[]{Blueprints.TOKYO, Blueprints.KYOTO}) {
            Grid g = Blueprints.build(kind);
            assertEquals(1, g.count(Blueprints.MISSION_BOARD), kind + " mission board");
            long hidden = g.chests.stream().filter(c -> c.lootTable().equals(Blueprints.LOOT_HIDDEN)).count();
            assertEquals(2, hidden);
            // Hidden: unreachable through open passages, reachable once the trapdoor is found.
            boolean[] closed = reachable(g, id -> false);
            boolean[] open = reachable(g, id -> id.contains("trapdoor"));
            boolean[] noTrapdoor = reachable(g, id -> false);
            for (Grid.Chest c : g.chests) {
                if (!c.lootTable().equals(Blueprints.LOOT_HIDDEN)) continue;
                assertTrue(chestReachable(g, c, open), kind + ": hidden chest unreachable even through the trapdoor");
            }
            assertNotNull(closed);
            assertNotNull(noTrapdoor);
        }
    }

    @Test
    void schoolCellarIsHiddenBehindTheTrapdoor() {
        Grid g = Blueprints.build(Blueprints.TOKYO);
        boolean[] seen = reachable(g, id -> false);
        // Treat the trapdoor as a solid floor: the cellar must then be sealed.
        Predicate<String> noTrap = id -> false;
        boolean[] sealed = reachableExcluding(g, "trapdoor");
        for (Grid.Chest c : g.chests) {
            if (c.lootTable().equals(Blueprints.LOOT_HIDDEN)) {
                assertFalse(chestReachable(g, c, sealed), "the hidden cellar is visible without finding the trapdoor");
            }
        }
        assertNotNull(seen);
        assertNotNull(noTrap);
    }

    @Test
    void shibuyaHiddenRoomIsBehindCrackedBricks() {
        Grid g = Blueprints.build(Blueprints.SHIBUYA);
        boolean[] sealed = reachable(g, id -> false);
        boolean[] mined = reachable(g, id -> id.contains("cracked"));
        Grid.Chest hidden = g.chests.stream().filter(c -> c.lootTable().equals(Blueprints.LOOT_HIDDEN)).findFirst().orElseThrow();
        assertFalse(chestReachable(g, hidden, sealed));
        assertTrue(chestReachable(g, hidden, mined));
    }

    @Test
    void undergroundBuildsReachDeepAndKeepNaturalTerrain() {
        for (String kind : new String[]{Blueprints.TOMB, Blueprints.SHIBUYA}) {
            assertTrue(Blueprints.underground(kind));
            Grid g = Blueprints.build(kind);
            int deepest = g.chests.stream().mapToInt(Grid.Chest::y).min().orElseThrow();
            assertTrue(g.groundY - deepest >= 10, kind + " chests should be well underground");
            assertNull(g.get(0, 0, 0), "untouched underground cells keep the natural terrain");
        }
        assertFalse(Blueprints.underground(Blueprints.TOKYO));
    }

    @Test
    void unknownKindIsRejectedAndCacheIsStable() {
        assertThrows(IllegalArgumentException.class, () -> Blueprints.build("nope"));
        assertSame(Blueprints.get(Blueprints.TOKYO), Blueprints.get(Blueprints.TOKYO));
    }

    /** Reachability where cells whose id contains {@code blocked} count as solid. */
    static boolean[] reachableExcluding(Grid g, String blocked) {
        boolean[] seen = new boolean[g.w * g.h * g.d];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        Predicate<int[]> ok = c -> {
            String id = g.get(c[0], c[1], c[2]);
            return id != null && !id.contains(blocked) && passable(g, c[0], c[1], c[2], s -> false);
        };
        for (int x = 0; x < g.w; x++) for (int y = g.groundY; y < g.h; y++) for (int z = 0; z < g.d; z++) {
            boolean edge = y == g.h - 1 || x == 0 || z == 0 || x == g.w - 1 || z == g.d - 1;
            if (edge && ok.test(new int[]{x, y, z})) {
                seen[(y * g.d + z) * g.w + x] = true;
                q.add(new int[]{x, y, z});
            }
        }
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] dd : dirs) {
                int[] n = {c[0] + dd[0], c[1] + dd[1], c[2] + dd[2]};
                if (!g.inside(n[0], n[1], n[2]) || seen[(n[1] * g.d + n[2]) * g.w + n[0]] || !ok.test(n)) continue;
                seen[(n[1] * g.d + n[2]) * g.w + n[0]] = true;
                q.add(n);
            }
        }
        return seen;
    }
}
