package com.jjkmod.content;

import com.jjkmod.server.ServerDomains;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * The Divine Sword (spec 11): exists only while its owner's Throne of Eternity is up. Can't be dropped, stored or kept
 * afterwards; right-click channels the selected technique (Blue, Red, Purple, Divine Flame, Black Flash), sneak +
 * right-click switches technique. Normal energy costs and cooldowns apply.
 */
public class DivineSwordItem extends Item {
    public DivineSwordItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) ServerDomains.swordUse(sp);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer p) || !ServerDomains.swordAllowed(p)) stack.setCount(0);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.divine_sword.desc").withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("item.jjkmod.divine_sword.use").withStyle(ChatFormatting.GRAY));
    }
}
