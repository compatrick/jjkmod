package com.jjkmod.content;

import com.jjkmod.core.spin.ProgressionService;
import com.jjkmod.server.ServerAbilities;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Heavenly Restriction scroll (creator decision, D-043): using it permanently unlocks the switchable trait.
 * Only used up on a real unlock (not in Creative, not when already unlocked).
 */
public class RestrictionScrollItem extends Item {
    public RestrictionScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            var r = ServerAbilities.useRestrictionScroll(sp, sp.isCreative());
            if (r == ProgressionService.RestrictionUnlock.UNLOCKED) sp.getItemInHand(hand).shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.scroll_heavenly_restriction.desc").withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("item.jjkmod.scroll_heavenly_restriction.use").withStyle(ChatFormatting.GRAY));
    }
}
