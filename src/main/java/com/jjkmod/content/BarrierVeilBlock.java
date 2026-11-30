package com.jjkmod.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Temporary barrier wall. It removes itself on a scheduled block tick, and scheduled ticks are saved with the chunk, so
 * barriers never outlive their duration, even across restarts or unloaded chunks.
 */
public class BarrierVeilBlock extends Block {
    public BarrierVeilBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }
}
