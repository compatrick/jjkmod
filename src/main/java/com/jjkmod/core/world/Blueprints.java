package com.jjkmod.core.world;

import java.util.List;

/**
 * Original block builds inspired by the series' locations (spec 17): Tokyo and Kyoto Jujutsu High, the Tombs of the
 * Star Corridor, a cursed Yasohachi-style bridge and a Shibuya underground station. Recognizable exteriors,
 * explorable interiors, randomized chests (loot tables) and hidden rooms. Placeholder-quality architecture until the
 * Phase 9 art pass; layouts are unit-tested for reachability and bounds.
 */
public final class Blueprints {
    private Blueprints() {}

    public static final String TOKYO = "tokyo_high";
    public static final String KYOTO = "kyoto_high";
    public static final String TOMB = "star_corridor";
    public static final String BRIDGE = "yasohachi_bridge";
    public static final String SHIBUYA = "shibuya_station";
    public static final List<String> KINDS = List.of(TOKYO, KYOTO, TOMB, BRIDGE, SHIBUYA);

    public static final String LOOT_SCHOOL = "jjkmod:chests/jujutsu_high";
    public static final String LOOT_HIDDEN = "jjkmod:chests/hidden_room";
    public static final String LOOT_TOMB = "jjkmod:chests/star_corridor";
    public static final String LOOT_BRIDGE = "jjkmod:chests/yasohachi_bridge";
    public static final String LOOT_SHIBUYA = "jjkmod:chests/shibuya_station";
    public static final String MISSION_BOARD = "jjkmod:mission_board";

    private static final java.util.Map<String, Grid> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** The (cached, shared, read-only by convention) blueprint for a kind. */
    public static Grid get(String kind) {
        return CACHE.computeIfAbsent(kind, Blueprints::build);
    }

    public static Grid build(String kind) {
        return switch (kind) {
            case TOKYO -> school(Palette.TOKYO);
            case KYOTO -> school(Palette.KYOTO);
            case TOMB -> tomb();
            case BRIDGE -> bridge();
            case SHIBUYA -> shibuya();
            default -> throw new IllegalArgumentException("Unknown structure kind " + kind);
        };
    }

    /** Whether the build sits mostly underground (spawns and placement differ). */
    public static boolean underground(String kind) {
        return TOMB.equals(kind) || SHIBUYA.equals(kind);
    }

    // ------------------------------------------------------------------ schools

    record Palette(String post, String fill, String floor, String roofStair, String roofSlab, String roofBlock,
                   String gate, String gateBeam, String wall, boolean pagoda) {
        static final Palette TOKYO = new Palette("minecraft:dark_oak_log", "minecraft:white_concrete", "minecraft:dark_oak_planks",
                "minecraft:deepslate_tile_stairs", "minecraft:deepslate_tile_slab", "minecraft:deepslate_tiles",
                "minecraft:red_concrete", "minecraft:polished_blackstone", "minecraft:stone_bricks", false);
        static final Palette KYOTO = new Palette("minecraft:red_concrete", "minecraft:birch_planks", "minecraft:spruce_planks",
                "minecraft:oxidized_cut_copper_stairs", "minecraft:oxidized_cut_copper_slab", "minecraft:oxidized_cut_copper",
                "minecraft:red_concrete", "minecraft:dark_oak_planks", "minecraft:mud_bricks", true);
    }

    private static final int SW = 39, SD = 39, SH = 26, SG = 6;

    private static Grid school(Palette p) {
        Grid g = new Grid(SW, SH, SD, SG);
        int y0 = SG; // first air layer above the ground
        // Ground: grass courtyard with a stone path from the gate to the main hall.
        g.fill(0, y0 - 1, 0, SW - 1, y0 - 1, SD - 1, "minecraft:grass_block");
        g.fill(17, y0 - 1, 0, 21, y0 - 1, 18, "minecraft:polished_andesite");
        // Perimeter wall with a gate gap.
        g.walls(0, y0, 0, SW - 1, y0 + 2, SD - 1, p.wall());
        g.walls(0, y0 + 3, 0, SW - 1, y0 + 3, SD - 1, "minecraft:stone_brick_slab");
        g.fill(16, y0, 0, 22, y0 + 3, 0, Grid.AIR);
        // Torii-style gate.
        g.fill(16, y0, 1, 16, y0 + 5, 1, p.gate());
        g.fill(22, y0, 1, 22, y0 + 5, 1, p.gate());
        g.fill(15, y0 + 4, 1, 23, y0 + 4, 1, p.gate());
        g.fill(14, y0 + 6, 1, 24, y0 + 6, 1, p.gateBeam());
        g.set(19, y0 + 5, 1, p.gateBeam());
        // Lantern posts along the path.
        for (int z = 4; z <= 16; z += 4) {
            for (int x : new int[]{16, 22}) {
                g.set(x, y0, z, "minecraft:stone_brick_wall");
                g.set(x, y0 + 1, z, "minecraft:lantern");
            }
        }

        mainHall(g, p, y0);
        dojo(g, p, y0);
        if (p.pagoda()) pagoda(g, p, y0); else dormitory(g, y0);
        tree(g, 4, y0, 33);
        tree(g, 34, y0, 33);
        return g;
    }

    /** Main hall x 9..29, z 18..32: hallway, two classrooms, mission board and a hidden cellar. */
    private static void mainHall(Grid g, Palette p, int y0) {
        int x1 = 9, x2 = 29, z1 = 18, z2 = 32, top = y0 + 5;
        g.fill(x1, y0 - 1, z1, x2, y0 - 1, z2, p.floor());
        g.walls(x1, y0, z1, x2, top, z2, p.fill());
        for (int x = x1; x <= x2; x += 4) {
            g.fill(x, y0, z1, x, top, z1, p.post());
            g.fill(x, y0, z2, x, top, z2, p.post());
        }
        for (int z = z1; z <= z2; z += 7) {
            g.fill(x1, y0, z, x1, top, z, p.post());
            g.fill(x2, y0, z, x2, top, z, p.post());
        }
        // Windows.
        for (int x = x1 + 2; x < x2; x += 4) {
            g.fill(x, y0 + 2, z1, x, y0 + 3, z1, "minecraft:glass");
            g.fill(x, y0 + 2, z2, x, y0 + 3, z2, "minecraft:glass");
        }
        // Entrance.
        g.fill(18, y0, z1, 20, y0 + 2, z1, Grid.AIR);
        // Ceiling.
        g.fill(x1, top + 1, z1, x2, top + 1, z2, p.floor());
        roof(g, p, x1 - 1, x2 + 1, z1 - 1, z2 + 1, top + 1);
        // Hallway wall (z = 22) with two classroom doorways; classroom divider at x = 19.
        g.fill(x1 + 1, y0, 22, x2 - 1, top, 22, p.floor());
        g.fill(13, y0, 22, 14, y0 + 2, 22, Grid.AIR);
        g.fill(24, y0, 22, 25, y0 + 2, 22, Grid.AIR);
        g.fill(19, y0, 23, 19, top, z2 - 1, p.floor());
        // Mission board in the hallway, beside the entrance.
        g.set(12, y0, 19, MISSION_BOARD);
        g.set(12, y0 + 1, 19, "minecraft:lantern");
        // Classroom A (west) and B (east): desks, lecterns, chests.
        for (int[] room : new int[][]{{10, 18}, {20, 28}}) {
            for (int x = room[0] + 1; x <= room[1] - 1; x += 2) {
                for (int z = 25; z <= 29; z += 2) g.set(x, y0, z, "minecraft:spruce_slab");
            }
            g.set((room[0] + room[1]) / 2, y0, 23, "minecraft:lectern");
            g.chest(room[1], y0, z2 - 1, Blueprints.LOOT_SCHOOL);
        }
        // Hidden cellar under classroom A: trapdoor beneath a carpet, ladder down.
        g.room(11, y0 - 6, 24, 17, y0 - 1, 30, "minecraft:stone_bricks");
        g.fill(11, y0 - 1, 24, 17, y0 - 1, 30, p.floor()); // the classroom floor is the cellar's ceiling
        g.set(14, y0 - 1, 29, "minecraft:spruce_trapdoor[half=top]");
        g.set(14, y0, 29, "minecraft:red_carpet");
        for (int y = y0 - 5; y <= y0 - 2; y++) g.set(14, y, 29, "minecraft:ladder[facing=north]");
        g.chest(12, y0 - 5, 25, LOOT_HIDDEN);
        g.chest(16, y0 - 5, 25, LOOT_HIDDEN);
        g.set(12, y0 - 5, 29, "minecraft:lantern");
    }

    /** A pitched roof over x1..x2, z1..z2 starting at height y, ridge along x. */
    private static void roof(Grid g, Palette p, int x1, int x2, int z1, int z2, int y) {
        int depth = z2 - z1 + 1;
        int steps = depth / 2;
        for (int k = 0; k < steps; k++) {
            g.fill(x1, y + k, z1 + k, x2, y + k, z1 + k, p.roofStair() + "[facing=south]");
            g.fill(x1, y + k, z2 - k, x2, y + k, z2 - k, p.roofStair() + "[facing=north]");
            // Gable ends.
            if (z1 + k + 1 <= z2 - k - 1) {
                g.fill(x1 + 1, y + k, z1 + k + 1, x1 + 1, y + k, z2 - k - 1, p.roofBlock());
                g.fill(x2 - 1, y + k, z1 + k + 1, x2 - 1, y + k, z2 - k - 1, p.roofBlock());
            }
        }
        if (depth % 2 == 1) g.fill(x1, y + steps, z1 + steps, x2, y + steps, z1 + steps, p.roofSlab());
    }

    /** Training hall (west of the path). */
    private static void dojo(Grid g, Palette p, int y0) {
        int x1 = 3, x2 = 13, z1 = 5, z2 = 13, top = y0 + 4;
        g.fill(x1, y0 - 1, z1, x2, y0 - 1, z2, "minecraft:spruce_planks");
        g.walls(x1, y0, z1, x2, top, z2, "minecraft:spruce_planks");
        for (int[] c : new int[][]{{x1, z1}, {x1, z2}, {x2, z1}, {x2, z2}}) g.fill(c[0], y0, c[1], c[0], top, c[1], "minecraft:spruce_log");
        g.fill(x2, y0, 8, x2, y0 + 2, 10, Grid.AIR); // door toward the path
        g.fill(x1, y0 + 2, 9, x1, y0 + 3, 9, "minecraft:glass");
        g.fill(x1 - 1, top + 1, z1 - 1, x2 + 1, top + 1, z2 + 1, p.roofSlab());
        g.fill(x1 + 1, top + 1, z1 + 1, x2 - 1, top + 1, z2 - 1, p.roofBlock());
        g.fill(x1 + 2, top + 2, z1 + 2, x2 - 2, top + 2, z2 - 2, p.roofSlab());
        g.set(5, y0, 7, "minecraft:target");
        g.set(5, y0, 11, "minecraft:target");
        g.set(8, y0, 12, "minecraft:hay_block");
        g.chest(4, y0, 12, LOOT_SCHOOL);
    }

    /** Dormitory (Tokyo, east of the path): two floors with beds. */
    private static void dormitory(Grid g, int y0) {
        int x1 = 25, x2 = 35, z1 = 5, z2 = 13;
        g.fill(x1, y0 - 1, z1, x2, y0 - 1, z2, "minecraft:oak_planks");
        g.walls(x1, y0, z1, x2, y0 + 7, z2, "minecraft:stone_bricks");
        g.fill(x1 + 1, y0 + 3, z1 + 1, x2 - 1, y0 + 3, z2 - 1, "minecraft:oak_planks");
        g.fill(x1 + 1, y0 + 8, z1, x2 - 1, y0 + 8, z2, "minecraft:dark_oak_slab");
        g.fill(x1, y0, 8, x1, y0 + 2, 10, Grid.AIR); // door toward the path
        for (int x = x1 + 2; x < x2; x += 3) {
            g.fill(x, y0 + 1, z1, x, y0 + 2, z1, "minecraft:glass");
            g.fill(x, y0 + 5, z1, x, y0 + 6, z1, "minecraft:glass");
        }
        // Stairs up (a ladder) and beds.
        for (int y = y0; y <= y0 + 3; y++) g.set(x2 - 1, y, z2 - 1, "minecraft:ladder[facing=north]");
        g.set(x2 - 1, y0 + 3, z2 - 1, "minecraft:ladder[facing=north]");
        for (int x : new int[]{27, 30}) {
            g.set(x, y0, 6, "minecraft:red_bed[part=foot,facing=south]");
            g.set(x, y0, 7, "minecraft:red_bed[part=head,facing=south]");
            g.set(x, y0 + 4, 6, "minecraft:blue_bed[part=foot,facing=south]");
            g.set(x, y0 + 4, 7, "minecraft:blue_bed[part=head,facing=south]");
        }
        g.chest(33, y0, 6, LOOT_SCHOOL);
        g.chest(33, y0 + 4, 6, LOOT_SCHOOL);
    }

    /** Pagoda (Kyoto, east of the path): five shrinking tiers. */
    private static void pagoda(Grid g, Palette p, int y0) {
        int cx = 30, cz = 9;
        g.fill(cx - 5, y0 - 1, cz - 5, cx + 5, y0 - 1, cz + 5, "minecraft:polished_andesite");
        int y = y0;
        for (int tier = 0; tier < 5; tier++) {
            int r = 4 - tier / 2 - (tier == 4 ? 1 : 0);
            int top = y + 2;
            g.walls(cx - r, y, cz - r, cx + r, top, cz + r, p.fill());
            for (int[] c : new int[][]{{-r, -r}, {-r, r}, {r, -r}, {r, r}}) g.fill(cx + c[0], y, cz + c[1], cx + c[0], top, cz + c[1], p.post());
            g.fill(cx - r - 1, top + 1, cz - r - 1, cx + r + 1, top + 1, cz + r + 1, p.roofSlab());
            g.fill(cx - r + 1, top + 1, cz - r + 1, cx + r - 1, top + 1, cz + r - 1, p.floor());
            y = top + 2;
        }
        g.fill(cx, y - 1, cz, cx, y + 1, cz, "minecraft:lightning_rod");
        g.fill(cx - 4, y0, cz, cx - 4, y0 + 1, cz, Grid.AIR); // door toward the path
        for (int yy = y0; yy <= y0 + 2; yy++) g.set(cx + 3, yy, cz + 3, "minecraft:ladder[facing=north]");
        g.chest(cx + 2, y0, cz - 3, LOOT_SCHOOL);
        g.chest(cx - 2, y0, cz + 3, LOOT_SCHOOL);
    }

    private static void tree(Grid g, int x, int y0, int z) {
        g.fill(x - 2, y0 + 3, z - 2, x + 2, y0 + 5, z + 2, "minecraft:cherry_leaves[persistent=true]");
        g.fill(x - 1, y0 + 6, z - 1, x + 1, y0 + 6, z + 1, "minecraft:cherry_leaves[persistent=true]");
        g.fill(x, y0, z, x, y0 + 4, z, "minecraft:cherry_log");
    }

    // ------------------------------------------------------------------ Tombs of the Star Corridor

    private static Grid tomb() {
        int w = 25, d = 46, h = 26, gy = 16;
        Grid g = new Grid(w, h, d, gy);
        int cx = 12;
        // Surface shrine and gate.
        g.fill(cx - 4, gy - 1, 0, cx + 4, gy - 1, 7, "minecraft:polished_andesite");
        g.fill(cx - 3, gy, 1, cx - 3, gy + 4, 1, "minecraft:polished_blackstone");
        g.fill(cx + 3, gy, 1, cx + 3, gy + 4, 1, "minecraft:polished_blackstone");
        g.fill(cx - 4, gy + 5, 1, cx + 4, gy + 5, 1, "minecraft:polished_blackstone_slab");
        g.walls(cx - 3, gy, 3, cx + 3, gy + 3, 7, "minecraft:chiseled_stone_bricks");
        g.fill(cx - 4, gy + 4, 2, cx + 4, gy + 4, 8, "minecraft:stone_brick_slab");
        g.fill(cx - 1, gy, 3, cx + 1, gy + 2, 3, Grid.AIR); // shrine door
        g.set(cx - 2, gy, 6, "minecraft:soul_lantern");
        g.set(cx + 2, gy, 6, "minecraft:soul_lantern");
        // Stairway down (enclosed).
        int floor = gy - 14;
        for (int k = 0; k <= 13; k++) {
            int z = 4 + k, fy = gy - 1 - k;
            g.fill(cx - 2, fy - 1, z, cx + 2, fy + 4, z, "minecraft:stone_bricks");
            g.fill(cx - 1, fy, z, cx + 1, fy + 3, z, Grid.AIR);
            g.fill(cx - 1, fy, z, cx + 1, fy, z, "minecraft:stone_brick_stairs[facing=north]");
            if (k == 0) g.fill(cx - 1, fy, z, cx + 1, fy, z, Grid.AIR);
        }
        // The Star Corridor: long hall with star lights in the ceiling.
        int z1 = 18, z2 = 37;
        g.room(cx - 4, floor - 1, z1, cx + 4, floor + 6, z2, "minecraft:deepslate_bricks");
        g.fill(cx - 1, floor, z1, cx + 1, floor + 3, z1, Grid.AIR);
        for (int z = z1 + 1; z < z2; z += 3) g.set(cx + ((z / 3) % 3) - 1, floor + 6, z, "minecraft:sea_lantern");
        // Burial alcoves with coffins and chests on both sides.
        for (int z = z1 + 3; z < z2 - 1; z += 6) {
            for (int side : new int[]{-1, 1}) {
                int wx = cx + side * 4, ax = cx + side * 6;
                g.room(Math.min(wx, ax) - (side < 0 ? 1 : 0), floor - 1, z - 2, Math.max(wx, ax) + (side > 0 ? 1 : 0), floor + 4, z + 2,
                        "minecraft:deepslate_tiles");
                g.fill(wx, floor, z - 1, wx, floor + 2, z + 1, Grid.AIR);
                g.set(cx + side * 5, floor, z, "minecraft:polished_deepslate_slab");
                g.chest(cx + side * 6, floor, z, LOOT_TOMB);
            }
        }
        // Burial chamber at the end of the corridor.
        g.room(cx - 7, floor - 1, z2, cx + 7, floor + 7, d - 1, "minecraft:deepslate_bricks");
        g.fill(cx - 1, floor, z2, cx + 1, floor + 3, z2, Grid.AIR);
        g.fill(cx - 1, floor, 41, cx + 1, floor, 43, "minecraft:polished_deepslate");
        g.set(cx, floor + 1, 42, "minecraft:chiseled_polished_blackstone");
        g.chest(cx - 5, floor, 43, LOOT_TOMB);
        g.chest(cx + 5, floor, 43, LOOT_TOMB);
        g.set(cx - 5, floor, 39, "minecraft:soul_lantern");
        g.set(cx + 5, floor, 39, "minecraft:soul_lantern");
        return g;
    }

    // ------------------------------------------------------------------ cursed Yasohachi-style bridge

    private static Grid bridge() {
        int w = 15, d = 43, h = 22, gy = 14;
        Grid g = new Grid(w, h, d, gy);
        int bx1 = 5, bx2 = 9;
        // The cursed ravine under the bridge.
        g.fill(1, gy - 11, 9, w - 2, gy - 1, d - 10, Grid.AIR);
        g.fill(1, gy - 12, 9, w - 2, gy - 12, d - 10, "minecraft:mud");
        g.fill(0, gy - 12, 8, w - 1, gy - 1, 8, "minecraft:packed_mud");
        g.fill(0, gy - 12, d - 9, w - 1, gy - 1, d - 9, "minecraft:packed_mud");
        g.fill(0, gy - 12, 9, 0, gy - 1, d - 10, "minecraft:packed_mud");
        g.fill(w - 1, gy - 12, 9, w - 1, gy - 1, d - 10, "minecraft:packed_mud");
        // Deck and red railings.
        g.fill(bx1, gy - 1, 0, bx2, gy - 1, d - 1, "minecraft:dark_oak_planks");
        g.fill(bx1 - 1, gy, 0, bx1 - 1, gy, d - 1, "minecraft:crimson_fence");
        g.fill(bx2 + 1, gy, 0, bx2 + 1, gy, d - 1, "minecraft:crimson_fence");
        for (int z = 0; z < d; z += 4) {
            for (int x : new int[]{bx1 - 1, bx2 + 1}) {
                g.fill(x, gy, z, x, gy + 1, z, "minecraft:red_concrete");
                g.set(x, gy + 2, z, "minecraft:lantern");
            }
        }
        // Pillars down to the ravine floor; a ladder climbs one of them, with a gap in the railing above.
        for (int z = 13; z <= 29; z += 8) {
            g.fill(bx1, gy - 11, z, bx1, gy - 2, z, "minecraft:dark_oak_log");
            g.fill(bx2, gy - 11, z, bx2, gy - 2, z, "minecraft:dark_oak_log");
        }
        for (int y = gy - 11; y <= gy - 1; y++) g.set(bx1 - 1, y, 13, "minecraft:ladder[facing=west]");
        g.fill(bx1 - 1, gy - 1, 13, bx1 - 1, gy - 1, 13, "minecraft:ladder[facing=west]");
        g.fill(bx1 - 1, gy, 13, bx1 - 1, gy + 2, 13, Grid.AIR);
        g.fill(bx1 - 1, gy - 1, 12, bx1 - 1, gy - 1, 14, "minecraft:dark_oak_log");
        g.set(bx1 - 1, gy - 1, 13, "minecraft:ladder[facing=west]");
        // A small roadside shrine with an offering box at the far end of the bridge.
        g.fill(6, gy, d - 2, 8, gy + 2, d - 2, "minecraft:spruce_planks");
        g.fill(6, gy + 3, d - 3, 8, gy + 3, d - 1, "minecraft:dark_oak_slab");
        g.chest(7, gy, d - 3, LOOT_BRIDGE);
        // The curse's nest at the bottom.
        g.chest(7, gy - 11, 21, LOOT_BRIDGE);
        g.chest(11, gy - 11, 25, LOOT_BRIDGE);
        g.set(3, gy - 11, 18, "minecraft:soul_lantern");
        g.set(11, gy - 11, 30, "minecraft:bone_block");
        g.set(2, gy - 11, 26, "minecraft:bone_block");
        return g;
    }

    // ------------------------------------------------------------------ Shibuya underground station

    private static Grid shibuya() {
        int w = 31, d = 33, h = 22, gy = 15;
        Grid g = new Grid(w, h, d, gy);
        int cx = 15;
        // Surface kiosk.
        g.fill(cx - 4, gy - 1, 0, cx + 4, gy - 1, 6, "minecraft:smooth_stone");
        g.walls(cx - 3, gy, 1, cx + 3, gy + 3, 6, "minecraft:light_gray_concrete");
        g.fill(cx - 3, gy + 3, 1, cx + 3, gy + 3, 6, "minecraft:yellow_concrete");
        g.fill(cx - 4, gy + 4, 0, cx + 4, gy + 4, 7, "minecraft:smooth_stone_slab");
        g.fill(cx - 1, gy, 1, cx + 1, gy + 2, 1, Grid.AIR);
        // Stairway down.
        int floor = gy - 12;
        for (int k = 0; k <= 11; k++) {
            int z = 3 + k, fy = gy - 1 - k;
            g.fill(cx - 2, fy - 1, z, cx + 2, fy + 4, z, "minecraft:smooth_stone");
            g.fill(cx - 1, fy, z, cx + 1, fy + 3, z, Grid.AIR);
            g.fill(cx - 1, fy, z, cx + 1, fy, z, "minecraft:smooth_stone_slab");
            if (k == 0) g.fill(cx - 1, fy, z, cx + 1, fy, z, Grid.AIR);
        }
        // Concourse and platform.
        int z1 = 15, z2 = d - 1;
        g.room(1, floor - 2, z1, w - 2, floor + 6, z2, "minecraft:smooth_stone");
        g.fill(2, floor - 1, z1 + 1, w - 3, floor - 1, z2 - 1, "minecraft:white_concrete");
        for (int x = 2; x <= w - 3; x++) for (int z = z1 + 1; z < z2; z++) if ((x + z) % 2 == 0) g.set(x, floor - 1, z, "minecraft:light_gray_concrete");
        g.fill(cx - 1, floor, z1, cx + 1, floor + 3, z1, Grid.AIR);
        for (int x = 4; x <= w - 5; x += 6) for (int z = z1 + 3; z <= 24; z += 6) g.fill(x, floor, z, x, floor + 5, z, "minecraft:quartz_pillar");
        for (int x = 3; x <= w - 4; x += 4) for (int z = z1 + 2; z < z2; z += 4) g.set(x, floor + 6, z, "minecraft:sea_lantern");
        // Ticket gates.
        for (int x = 3; x <= w - 4; x++) if (x % 3 != 0) g.set(x, floor, 18, "minecraft:iron_bars");
        // Tracks one block down, with a yellow platform edge.
        g.fill(2, floor - 1, 26, w - 3, floor - 1, 26, "minecraft:yellow_concrete");
        g.fill(2, floor - 1, 27, w - 3, floor - 1, z2 - 1, Grid.AIR);
        g.fill(2, floor - 2, 27, w - 3, floor - 2, z2 - 1, "minecraft:gravel");
        g.fill(2, floor - 1, 29, w - 3, floor - 1, 29, "minecraft:rail[shape=east_west]");
        g.fill(2, floor - 1, 30, w - 3, floor - 1, 30, "minecraft:rail[shape=east_west]");
        // Lockers and a kiosk counter.
        g.chest(3, floor, 20, LOOT_SHIBUYA);
        g.chest(w - 4, floor, 20, LOOT_SHIBUYA);
        g.chest(cx + 6, floor, 24, LOOT_SHIBUYA);
        g.fill(cx - 7, floor, 24, cx - 5, floor, 24, "minecraft:smooth_quartz_slab");
        // Hidden maintenance room behind cracked bricks (mine through to find it).
        g.room(w - 7, floor - 1, 5, w - 2, floor + 4, z1, "minecraft:stone_bricks");
        g.fill(w - 5, floor, z1, w - 4, floor + 1, z1, "minecraft:cracked_stone_bricks");
        g.chest(w - 4, floor, 7, LOOT_HIDDEN);
        g.set(w - 6, floor, 7, "minecraft:lantern");
        return g;
    }
}
