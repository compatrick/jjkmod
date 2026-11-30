package com.jjkmod.registry;

import com.jjkmod.JjkMod;
import com.jjkmod.content.BarrierVeilBlock;
import com.jjkmod.content.TrainingScrollItem;
import com.jjkmod.core.technique.Technique;
import com.jjkmod.core.technique.TechniqueRoster;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

/** Blocks, items and the creative tab. */
public final class ModContent {
    private ModContent() {}

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(JjkMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkMod.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, JjkMod.MODID);

    /** Temporary wall from Basic Barrier Technique. Unbreakable, no drops, removes itself on a scheduled tick. */
    public static final DeferredBlock<BarrierVeilBlock> BARRIER_VEIL = BLOCKS.registerBlock("barrier_veil", BarrierVeilBlock::new,
            p -> p.mapColor(MapColor.COLOR_PURPLE).strength(-1.0f, 3600000.0f).noLootTable().noOcclusion()
                    .sound(SoundType.AMETHYST).lightLevel(s -> 6).pushReaction(PushReaction.BLOCK)
                    .isValidSpawn((s, l, pos, type) -> false).isRedstoneConductor((s, l, pos) -> false)
                    .isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false));

    /** One training scroll per available universal technique (Domain Amplification has none until its rules exist). */
    public static final Map<String, DeferredItem<TrainingScrollItem>> SCROLLS = new LinkedHashMap<>();

    static {
        for (Technique t : TechniqueRoster.defaults().available()) {
            String path = "scroll_" + t.id().substring(t.id().indexOf(':') + 1);
            SCROLLS.put(t.id(), ITEMS.registerItem(path, props -> new TrainingScrollItem(props, t.id()),
                    p -> p.stacksTo(16).rarity(Rarity.UNCOMMON)));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.jjkmod"))
            .icon(() -> new ItemStack(SCROLLS.values().iterator().next().get()))
            .displayItems((params, out) -> SCROLLS.values().forEach(s -> out.accept(s.get())))
            .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
