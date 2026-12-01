package com.jjkmod.content;

import com.jjkmod.server.ServerMissions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Mission board found in the Jujutsu High schools (spec 17). Use it to see and accept missions. */
public class MissionBoardBlock extends Block {
    public MissionBoardBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) ServerMissions.openBoard(sp, pos);
        return InteractionResult.SUCCESS;
    }
}
