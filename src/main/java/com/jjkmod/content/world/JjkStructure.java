package com.jjkmod.content.world;

import com.jjkmod.core.world.Blueprints;
import com.jjkmod.core.world.Grid;
import com.jjkmod.registry.ModWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Code-built Jujutsu VR structures (spec 17). One structure type; the {@code kind} field picks the blueprint, so every
 * location is a small datapack JSON (biomes, spacing, terrain adaptation and curse spawns are all data-driven).
 */
public class JjkStructure extends Structure {
    public static final MapCodec<JjkStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            Codec.STRING.fieldOf("kind").forGetter(s -> s.kind)
    ).apply(i, JjkStructure::new));

    /** Max height difference across the footprint for surface builds (no schools on cliffs). */
    private static final int MAX_SLOPE = 8;

    private final String kind;

    public JjkStructure(StructureSettings settings, String kind) {
        super(settings);
        if (!Blueprints.KINDS.contains(kind)) throw new IllegalArgumentException("Unknown jjkmod structure kind " + kind);
        this.kind = kind;
    }

    public String kind() { return kind; }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        Grid g = Blueprints.get(kind);
        int x0 = ctx.chunkPos().getMinBlockX();
        int z0 = ctx.chunkPos().getMinBlockZ();
        int[][] probes = {{0, 0}, {g.w - 1, 0}, {0, g.d - 1}, {g.w - 1, g.d - 1}, {g.w / 2, g.d / 2}};
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int[] p : probes) {
            int h = ctx.chunkGenerator().getFirstOccupiedHeight(x0 + p[0], z0 + p[1], Heightmap.Types.WORLD_SURFACE_WG,
                    ctx.heightAccessor(), ctx.randomState());
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        if (max - min > MAX_SLOPE) return Optional.empty();
        int seaLevel = ctx.chunkGenerator().getSeaLevel();
        if (min < seaLevel) return Optional.empty(); // not in water
        // The ground layer of the blueprint sits on the lowest probe (foundations fill any gap below).
        int groundY = min + 1;
        BlockPos origin = new BlockPos(x0, groundY - g.groundY, z0);
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new JjkPiece(kind, origin))));
    }

    @Override
    public StructureType<?> type() {
        return ModWorldgen.JJK_STRUCTURE.get();
    }
}
