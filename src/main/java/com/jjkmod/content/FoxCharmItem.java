package com.jjkmod.content;

import com.jjkmod.server.ServerGod;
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
 * Fox Charm (proposed Fox Spirit unlock, D-074): a rare find in hidden rooms and Kyoto Jujutsu High. Using it unlocks
 * Fox Spirit permanently. Fox is required for God of Jujutsu, so it must be legitimately obtainable.
 */
public class FoxCharmItem extends Item {
    public FoxCharmItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && ServerGod.useFoxCharm(sp)) {
            if (!sp.isCreative()) player.getItemInHand(hand).shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.fox_charm.desc").withStyle(ChatFormatting.GOLD));
    }
}
