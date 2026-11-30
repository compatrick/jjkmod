package com.jjkmod.content;

import com.jjkmod.core.technique.TechniqueRoster;
import com.jjkmod.server.TrainingManager;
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
 * Universal technique training scroll (spec 12): use it to enter a private, safe training ground. The scroll is only
 * consumed when the technique is learned for the first time, so failed or repeated practice costs nothing.
 */
public class TrainingScrollItem extends Item {
    private final String techniqueId;

    public TrainingScrollItem(Properties properties, String techniqueId) {
        super(properties);
        this.techniqueId = techniqueId;
    }

    public String techniqueId() { return techniqueId; }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            TrainingManager.startTechnique(sp, techniqueId, false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        TechniqueRoster.defaults().get(techniqueId).ifPresent(t -> {
            tooltip.accept(Component.translatable("item.jjkmod.scroll.teaches", t.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.accept(Component.translatable("item.jjkmod.scroll.use").withStyle(ChatFormatting.GRAY));
        });
    }
}
