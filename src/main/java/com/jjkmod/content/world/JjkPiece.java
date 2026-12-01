package com.jjkmod.content.world;

import com.jjkmod.JjkMod;
import com.jjkmod.core.world.Blueprints;
import com.jjkmod.core.world.Grid;
import com.jjkmod.registry.ModWorldgen;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Places a {@link Blueprints} grid. Called once per chunk the piece overlaps; only cells inside that chunk's box are
 * written, so large builds generate safely across chunk borders.
 */
public class JjkPiece extends StructurePiece {
    /** Foundations reach at most this far down to the natural ground. */
    private static final int MAX_FOUNDATION = 16;
    private static final Map<String, BlockState> STATES = new ConcurrentHashMap<>();

    private final String kind;
    private final BlockPos origin;

    public JjkPiece(String kind, BlockPos origin) {
        super(ModWorldgen.JJK_PIECE.get(), 0, box(kind, origin));
        this.kind = kind;
        this.origin = origin;
    }

    public JjkPiece(CompoundTag tag) {
        super(ModWorldgen.JJK_PIECE.get(), tag);
        this.kind = tag.getStringOr("kind", Blueprints.TOKYO);
        this.origin = new BlockPos(tag.getIntOr("ox", 0), tag.getIntOr("oy", 0), tag.getIntOr("oz", 0));
    }

    private static BoundingBox box(String kind, BlockPos o) {
        Grid g = Blueprints.get(kind);
        return new BoundingBox(o.getX(), o.getY() - MAX_FOUNDATION, o.getZ(), o.getX() + g.w - 1, o.getY() + g.h - 1, o.getZ() + g.d - 1);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("kind", kind);
        tag.putInt("ox", origin.getX());
        tag.putInt("oy", origin.getY());
        tag.putInt("oz", origin.getZ());
    }

    /** Parses "namespace:block[prop=value]" once; unknown ids fall back to air and are logged. */
    public static BlockState state(String id) {
        return STATES.computeIfAbsent(id, s -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, s, false).blockState();
            } catch (Exception e) {
                JjkMod.LOGGER.error("Bad blueprint block '{}': {}", s, e.getMessage());
                return Blocks.AIR.defaultBlockState();
            }
        });
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
                            BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        place(level, random, box);
    }

    /** Writes every blueprint cell inside {@code box} (also used by GameTests and /jujutsu structure place). */
    public void place(WorldGenLevel level, RandomSource random, BoundingBox box) {
        Grid g = Blueprints.get(kind);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < g.h; y++) {
            for (int z = 0; z < g.d; z++) {
                for (int x = 0; x < g.w; x++) {
                    String id = g.get(x, y, z);
                    if (id == null) continue;
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!box.isInside(pos)) continue;
                    level.setBlock(pos, state(id), Block.UPDATE_CLIENTS);
                }
            }
        }
        foundations(level, g, box, pos);
        for (Grid.Chest c : g.chests) {
            pos.set(origin.getX() + c.x(), origin.getY() + c.y(), origin.getZ() + c.z());
            if (!box.isInside(pos)) continue;
            ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(c.lootTable()));
            RandomizableContainer.setBlockEntityLootTable(level, random, pos.immutable(), key);
        }
    }

    /** Fills the gap under the ground layer down to natural ground, so builds never float. */
    private void foundations(WorldGenLevel level, Grid g, BoundingBox box, BlockPos.MutableBlockPos pos) {
        int gy = g.groundY - 1;
        for (int z = 0; z < g.d; z++) {
            for (int x = 0; x < g.w; x++) {
                String ground = g.get(x, gy, z);
                if (ground == null) continue;
                BlockState fill = ground.contains("grass") ? Blocks.DIRT.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
                for (int dy = 1; dy <= MAX_FOUNDATION; dy++) {
                    int y = gy - dy;
                    if (y >= 0 && g.get(x, y, z) != null) break; // the blueprint itself defines this cell
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!box.isInside(pos)) break;
                    BlockState here = level.getBlockState(pos);
                    if (!here.isAir() && here.getFluidState().isEmpty() && !here.canBeReplaced()) break;
                    level.setBlock(pos, fill, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    public String kind() { return kind; }

    public BlockPos origin() { return origin; }
}
