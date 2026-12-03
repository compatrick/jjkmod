package com.jjkmod.content;

import com.jjkmod.core.challenge.TojiChallenge;
import com.jjkmod.server.ServerToji;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Inverted Spear of Heaven (spec 7, 14): a cursed tool that pierces Infinity. With Limitless active, hold use for
 * 5 seconds to channel into it and summon Toji (the Honored One challenge).
 */
public class InvertedSpearItem extends Item {
    public InvertedSpearItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && !ServerToji.canChannel(sp, true)) return InteractionResult.FAIL;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.SPEAR;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer p)) return;
        int used = getUseDuration(stack, entity) - remaining;
        com.jjkmod.server.Fx.send(sl, ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), 6, 0.4, 0.4, 0.4, 0.4);
        if (used % 20 == 0) {
            p.displayClientMessage(Component.translatable("jjkmod.toji.channeling", (TojiChallenge.CHANNEL_TICKS - used) / 20), true);
        }
        if (used >= TojiChallenge.CHANNEL_TICKS) {
            p.stopUsingItem();
            ServerToji.begin(p, stack);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.inverted_spear_of_heaven.desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.jjkmod.inverted_spear_of_heaven.channel").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
