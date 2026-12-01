package com.jjkmod.content;

import com.jjkmod.server.ServerVessel;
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
 * One of Sukuna's fingers (spec 5). Renewable (Finger Bearers, loot), tradeable, and each player has their own count.
 * A first-time eater sees the extraction instructions before eating (the risk is never a surprise); vessels eat directly.
 * Never used up in Creative.
 */
public class SukunaFingerItem extends Item {
    public SukunaFingerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) ServerVessel.onUse(sp, hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.sukuna_finger.desc").withStyle(ChatFormatting.DARK_RED));
        tooltip.accept(Component.translatable("item.jjkmod.sukuna_finger.warn").withStyle(ChatFormatting.GRAY));
    }
}
