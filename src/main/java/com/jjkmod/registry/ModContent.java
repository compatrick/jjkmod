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
    private static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(JjkMod.MODID);

    /** Temporary wall from Basic Barrier Technique. Unbreakable, no drops, removes itself on a scheduled tick. */
    public static final DeferredBlock<BarrierVeilBlock> BARRIER_VEIL = BLOCKS.registerBlock("barrier_veil", BarrierVeilBlock::new,
            p -> p.mapColor(MapColor.COLOR_PURPLE).strength(-1.0f, 3600000.0f).noLootTable().noOcclusion()
                    .sound(SoundType.AMETHYST).lightLevel(s -> 6).pushReaction(PushReaction.BLOCK)
                    .isValidSpawn((s, l, pos, type) -> false).isRedstoneConductor((s, l, pos) -> false)
                    .isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false));

    /** Conjured blocks (Construction, Ice Formation, Disaster Plants): same self-removing behaviour as the barrier. */
    public static final DeferredBlock<BarrierVeilBlock> CONJURED_ICE = BLOCKS.registerBlock("conjured_ice", BarrierVeilBlock::new,
            p -> p.mapColor(MapColor.ICE).strength(-1.0f, 3600000.0f).noLootTable().noOcclusion().sound(SoundType.GLASS)
                    .friction(0.98f).pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, pos, type) -> false)
                    .isRedstoneConductor((s, l, pos) -> false).isSuffocating((s, l, pos) -> false).isViewBlocking((s, l, pos) -> false));
    public static final DeferredBlock<BarrierVeilBlock> CONJURED_STONE = BLOCKS.registerBlock("conjured_stone", BarrierVeilBlock::new,
            p -> p.mapColor(MapColor.STONE).strength(-1.0f, 3600000.0f).noLootTable().sound(SoundType.STONE)
                    .pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, pos, type) -> false));
    public static final DeferredBlock<BarrierVeilBlock> CONJURED_ROOTS = BLOCKS.registerBlock("conjured_roots", BarrierVeilBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(-1.0f, 3600000.0f).noLootTable().sound(SoundType.WOOD)
                    .pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, pos, type) -> false));


    /** Technique projectile (never saved). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.CursedProjectile>> CURSED_PROJECTILE =
            ENTITIES.registerEntityType("cursed_projectile", com.jjkmod.content.CursedProjectile::new,
                    net.minecraft.world.entity.MobCategory.MISC,
                    b -> b.sized(0.4f, 0.4f).noSave().clientTrackingRange(6).updateInterval(1));

    /** Cursed spirits (spec 17): Grade 4-1 curses and Finger Bearers. Zombie body placeholder until Phase 9. */
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.CursedSpirit>> CURSED_SPIRIT =
            ENTITIES.registerEntityType("cursed_spirit", com.jjkmod.content.CursedSpirit::new,
                    net.minecraft.world.entity.MobCategory.MONSTER, b -> b.sized(0.6f, 1.95f).clientTrackingRange(8));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.CursedSpirit>> FINGER_BEARER =
            ENTITIES.registerEntityType("finger_bearer", com.jjkmod.content.CursedSpirit::fingerBearer,
                    net.minecraft.world.entity.MobCategory.MONSTER, b -> b.sized(0.6f, 1.95f).clientTrackingRange(8));

    /** One of Sukuna's fingers (spec 5). */
    public static final DeferredItem<com.jjkmod.content.SukunaFingerItem> SUKUNA_FINGER = ITEMS.registerItem("sukuna_finger",
            com.jjkmod.content.SukunaFingerItem::new, p -> p.stacksTo(20).rarity(Rarity.EPIC));

    // ---- cursed tools (spec 14)
    /** Cancels techniques on contact and pierces Infinity. */
    public static final DeferredItem<net.minecraft.world.item.Item> INVERTED_SPEAR = ITEMS.registerItem("inverted_spear_of_heaven",
            net.minecraft.world.item.Item::new, p -> p.sword(net.minecraft.world.item.ToolMaterial.DIAMOND, 4f, -2.6f).rarity(Rarity.EPIC));
    /** Bypasses conventional armor. */
    public static final DeferredItem<net.minecraft.world.item.Item> SPLIT_SOUL_KATANA = ITEMS.registerItem("split_soul_katana",
            net.minecraft.world.item.Item::new, p -> p.sword(net.minecraft.world.item.ToolMaterial.IRON, 4f, -2.2f).rarity(Rarity.EPIC));
    /** Damage scales with physical strength. */
    public static final DeferredItem<net.minecraft.world.item.Item> PLAYFUL_CLOUD = ITEMS.registerItem("playful_cloud",
            net.minecraft.world.item.Item::new, p -> p.sword(net.minecraft.world.item.ToolMaterial.IRON, 2f, -2.8f).rarity(Rarity.EPIC));
    /** Extends reach while held. */
    public static final DeferredItem<net.minecraft.world.item.Item> CHAIN_OF_A_THOUSAND_MILES = ITEMS.registerItem("chain_of_a_thousand_miles",
            net.minecraft.world.item.Item::new, p -> p.stacksTo(1).rarity(Rarity.EPIC).attributes(
                    net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE,
                                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                                            net.minecraft.resources.Identifier.fromNamespaceAndPath(JjkMod.MODID, "chain_reach"), 5.0,
                                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                                            net.minecraft.resources.Identifier.fromNamespaceAndPath(JjkMod.MODID, "chain_damage"), 4.0,
                                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                            .build()));

    /** Unlocks the Heavenly Restriction trait (D-043). Found with the other scrolls (Phase 5 loot). */
    public static final DeferredItem<com.jjkmod.content.RestrictionScrollItem> RESTRICTION_SCROLL = ITEMS.registerItem(
            "scroll_heavenly_restriction", com.jjkmod.content.RestrictionScrollItem::new, p -> p.stacksTo(16).rarity(Rarity.RARE));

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
            .displayItems((params, out) -> {
                SCROLLS.values().forEach(s -> out.accept(s.get()));
                out.accept(RESTRICTION_SCROLL.get());
                out.accept(SUKUNA_FINGER.get());
                out.accept(INVERTED_SPEAR.get());
                out.accept(SPLIT_SOUL_KATANA.get());
                out.accept(PLAYFUL_CLOUD.get());
                out.accept(CHAIN_OF_A_THOUSAND_MILES.get());
            })
            .build());

    public static void register(IEventBus modBus) {
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) -> {
            e.put(CURSED_SPIRIT.get(), net.minecraft.world.entity.monster.zombie.Zombie.createAttributes()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0).build());
            e.put(FINGER_BEARER.get(), net.minecraft.world.entity.monster.zombie.Zombie.createAttributes()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0).build());
        });
        modBus.addListener((net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent e) -> {
            e.register(CURSED_SPIRIT.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules,
                    net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
            e.register(FINGER_BEARER.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    net.minecraft.world.entity.monster.Monster::checkMonsterSpawnRules,
                    net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        ENTITIES.register(modBus);
    }
}
