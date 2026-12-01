package com.jjkmod.core.world;

import java.util.ArrayList;
import java.util.List;

/**
 * A structure blueprint as a 3D grid of block ids ("minecraft:stone_bricks", optionally with properties such as
 * "minecraft:oak_stairs[facing=north]"). Cells at or above {@link #groundY} default to air (the build clears its
 * space); cells below default to {@code null}, meaning "keep the natural terrain". Pure Java, so layouts are
 * unit-testable.
 */
public final class Grid {
    public static final String AIR = "minecraft:air";

    public record Chest(int x, int y, int z, String lootTable) {}

    public final int w, h, d, groundY;
    private final String[] cells;
    public final List<Chest> chests = new ArrayList<>();

    public Grid(int w, int h, int d, int groundY) {
        this.w = w;
        this.h = h;
        this.d = d;
        this.groundY = groundY;
        this.cells = new String[w * h * d];
        for (int y = groundY; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) cells[i(x, y, z)] = AIR;
    }

    private int i(int x, int y, int z) {
        return (y * d + z) * w + x;
    }

    public boolean inside(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < d;
    }

    public void set(int x, int y, int z, String id) {
        if (inside(x, y, z)) cells[i(x, y, z)] = id;
    }

    /** The block id, or null for "natural terrain". Outside the grid: null. */
    public String get(int x, int y, int z) {
        return inside(x, y, z) ? cells[i(x, y, z)] : null;
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, String id) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, id);
    }

    /** The four side walls of a box (no floor or ceiling). */
    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, String id) {
        fill(x1, y1, z1, x2, y2, z1, id);
        fill(x1, y1, z2, x2, y2, z2, id);
        fill(x1, y1, z1, x1, y2, z2, id);
        fill(x2, y1, z1, x2, y2, z2, id);
    }

    /** A closed room: shell of {@code id}, air inside. */
    public void room(int x1, int y1, int z1, int x2, int y2, int z2, String id) {
        fill(x1, y1, z1, x2, y2, z2, id);
        fill(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1, AIR);
    }

    public void chest(int x, int y, int z, String lootTable) {
        set(x, y, z, "minecraft:chest");
        chests.add(new Chest(x, y, z, lootTable));
    }

    public int count(String idPrefix) {
        int n = 0;
        for (String c : cells) if (c != null && c.startsWith(idPrefix)) n++;
        return n;
    }
}
