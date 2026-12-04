package com.jjkmod.content;

import com.jjkmod.core.vow.VowRules;
import com.jjkmod.server.ServerVows;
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
 * A Binding Vow scroll (spec 18), found in school chests. Using it teaches the vow (it is then sworn, with a cost and
 * benefit confirmation, from Jujutsu Menu > Binding Vows). Used up only when it teaches something new.
 */
public class VowScrollItem extends Item {
    private final String vow;

    public VowScrollItem(Properties properties, String vow) {
        super(properties);
        this.vow = vow;
    }

    public String vow() {
        return vow;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && ServerVows.learn(sp, vow)) sp.getItemInHand(hand).shrink(1);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("jjkmod.vow." + vow + ".cost").withStyle(ChatFormatting.RED));
        tooltip.accept(Component.translatable("jjkmod.vow." + vow + ".benefit").withStyle(ChatFormatting.GREEN));
        tooltip.accept(Component.translatable("jjkmod.vow.scroll_use").withStyle(ChatFormatting.GRAY));
    }

    /** All five vow ids, for registration. */
    public static String[] ids() {
        VowRules.Vow[] vs = VowRules.Vow.values();
        String[] out = new String[vs.length];
        for (int i = 0; i < vs.length; i++) out[i] = vs[i].id;
        return out;
    }
}
