package com.jjkmod.content;

import com.jjkmod.server.ServerMahoraga;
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

/** The Choosing Ritual's focus (proposed activation item, D-060). Use it to summon Mahoraga; not consumed. */
public class RitualWheelItem extends Item {
    public RitualWheelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) ServerMahoraga.startRitual(sp);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.jjkmod.ritual_wheel.desc").withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("item.jjkmod.ritual_wheel.warn").withStyle(ChatFormatting.GRAY));
    }
}
