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

    /** A Domain Expansion's visible set piece (Phase 9): inert, unsaved, tracked out to the domain's full size. */
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.DomainPiece>> DOMAIN_PIECE =
            ENTITIES.registerEntityType("domain_piece", com.jjkmod.content.DomainPiece::new,
                    net.minecraft.world.entity.MobCategory.MISC,
                    b -> b.sized(0.5f, 0.5f).noSave().noSummon().fireImmune().clientTrackingRange(12).updateInterval(20));

    /** Cursed spirits (spec 17): Grade 4-1 curses and Finger Bearers, each with its own model (Phase 9). */
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.CursedSpirit>> CURSED_SPIRIT =
            ENTITIES.registerEntityType("cursed_spirit", com.jjkmod.content.CursedSpirit::new,
                    net.minecraft.world.entity.MobCategory.MONSTER, b -> b.sized(0.6f, 1.95f).clientTrackingRange(8));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.entity.EntityType<?>,
            net.minecraft.world.entity.EntityType<com.jjkmod.content.CursedSpirit>> FINGER_BEARER =
            ENTITIES.registerEntityType("finger_bearer", com.jjkmod.content.CursedSpirit::fingerBearer,
                    net.minecraft.world.entity.MobCategory.MONSTER, b -> b.sized(0.6f, 1.95f).clientTrackingRange(8));

    // ---- Phase 5b/5c: bosses and Disaster Curses (zombie body placeholder until Phase 9; bosses are never saved)
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.TojiBoss>> TOJI =
            ENTITIES.registerEntityType("toji", com.jjkmod.content.TojiBoss::new, net.minecraft.world.entity.MobCategory.MONSTER,
                    b -> b.sized(0.6f, 1.95f).clientTrackingRange(10).noSave().fireImmune());
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.MahoragaBoss>> MAHORAGA =
            ENTITIES.registerEntityType("mahoraga", com.jjkmod.content.MahoragaBoss::new, net.minecraft.world.entity.MobCategory.MONSTER,
                    b -> b.sized(1.0f, 3.2f).clientTrackingRange(10).noSave().fireImmune());
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.DisasterCurse>> JOGO =
            disaster("jogo", com.jjkmod.content.DisasterCurse.Kind.JOGO);
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.DisasterCurse>> DAGON =
            disaster("dagon", com.jjkmod.content.DisasterCurse.Kind.DAGON);
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.DisasterCurse>> HANAMI =
            disaster("hanami", com.jjkmod.content.DisasterCurse.Kind.HANAMI);
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.DisasterCurse>> MAHITO =
            disaster("mahito", com.jjkmod.content.DisasterCurse.Kind.MAHITO);

    private static DeferredHolder<net.minecraft.world.entity.EntityType<?>, net.minecraft.world.entity.EntityType<com.jjkmod.content.DisasterCurse>> disaster(
            String name, com.jjkmod.content.DisasterCurse.Kind kind) {
        return ENTITIES.registerEntityType(name, (type, level) -> new com.jjkmod.content.DisasterCurse(type, level, kind),
                net.minecraft.world.entity.MobCategory.MONSTER, b -> b.sized(0.7f, 2.1f).clientTrackingRange(10));
    }

    /** Mission board (spec 17), placed in the schools. */
    public static final DeferredBlock<com.jjkmod.content.MissionBoardBlock> MISSION_BOARD = BLOCKS.registerBlock("mission_board",
            com.jjkmod.content.MissionBoardBlock::new, p -> p.mapColor(MapColor.WOOD).strength(2.5f).sound(SoundType.WOOD));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> MISSION_BOARD_ITEM = ITEMS.registerSimpleBlockItem(MISSION_BOARD);

    /** The Choosing Ritual's focus (spec 6, proposed D-060). */
    public static final DeferredItem<com.jjkmod.content.RitualWheelItem> RITUAL_WHEEL = ITEMS.registerItem("ritual_wheel",
            com.jjkmod.content.RitualWheelItem::new, p -> p.stacksTo(1).rarity(Rarity.EPIC));

    /** Throne of Eternity's Divine Sword (spec 11): only exists while the Throne is up; not in the creative tab. */
    public static final DeferredItem<com.jjkmod.content.DivineSwordItem> DIVINE_SWORD = ITEMS.registerItem("divine_sword",
            com.jjkmod.content.DivineSwordItem::new, p -> p.sword(net.minecraft.world.item.ToolMaterial.NETHERITE, 10f, -2.4f)
                    .rarity(Rarity.EPIC).stacksTo(1).fireResistant());

    /** The Divine Token: the Jujutsu VR advancement tab's icon (spec 19: "gold token icon"). Decorative. */
    public static final DeferredItem<net.minecraft.world.item.Item> DIVINE_TOKEN = ITEMS.registerItem("divine_token",
            net.minecraft.world.item.Item::new, p -> p.stacksTo(1).rarity(Rarity.EPIC));

    /** Fox Charm (proposed Fox Spirit unlock, D-074). */
    public static final DeferredItem<com.jjkmod.content.FoxCharmItem> FOX_CHARM = ITEMS.registerItem("fox_charm",
            com.jjkmod.content.FoxCharmItem::new, p -> p.stacksTo(1).rarity(Rarity.EPIC));

    /** One of Sukuna's fingers (spec 5). */
    public static final DeferredItem<com.jjkmod.content.SukunaFingerItem> SUKUNA_FINGER = ITEMS.registerItem("sukuna_finger",
            com.jjkmod.content.SukunaFingerItem::new, p -> p.stacksTo(20).rarity(Rarity.EPIC));

    // ---- cursed tools (spec 14)
    /** Cancels techniques on contact and pierces Infinity. */
    public static final DeferredItem<com.jjkmod.content.InvertedSpearItem> INVERTED_SPEAR = ITEMS.registerItem("inverted_spear_of_heaven",
            com.jjkmod.content.InvertedSpearItem::new, p -> p.sword(net.minecraft.world.item.ToolMaterial.DIAMOND, 4f, -2.6f).rarity(Rarity.EPIC));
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

    /** One scroll per Binding Vow (spec 18), found in school chests (20%, D-064/D-090). */
    public static final Map<String, DeferredItem<com.jjkmod.content.VowScrollItem>> VOW_SCROLLS = new LinkedHashMap<>();

    static {
        for (String vow : com.jjkmod.content.VowScrollItem.ids()) {
            VOW_SCROLLS.put(vow, ITEMS.registerItem("vow_" + vow, props -> new com.jjkmod.content.VowScrollItem(props, vow),
                    p -> p.stacksTo(16).rarity(Rarity.RARE)));
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.jjkmod"))
            .icon(() -> new ItemStack(SCROLLS.values().iterator().next().get()))
            .displayItems((params, out) -> {
                SCROLLS.values().forEach(s -> out.accept(s.get()));
                VOW_SCROLLS.values().forEach(s -> out.accept(s.get()));
                out.accept(RESTRICTION_SCROLL.get());
                out.accept(SUKUNA_FINGER.get());
                out.accept(RITUAL_WHEEL.get());
                out.accept(FOX_CHARM.get());
                out.accept(MISSION_BOARD_ITEM.get());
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
            for (var t : java.util.List.of(JOGO.get(), DAGON.get(), HANAMI.get(), MAHITO.get())) {
                e.put(t, net.minecraft.world.entity.monster.zombie.Zombie.createAttributes()
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0)
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 180)
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE, 40)
                        .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 0.6).build());
            }
            e.put(TOJI.get(), net.minecraft.world.entity.monster.zombie.Zombie.createAttributes()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 500)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 7)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0.32)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE, 48)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 0.8).build());
            e.put(MAHORAGA.get(), net.minecraft.world.entity.monster.zombie.Zombie.createAttributes()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 400)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, 10)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0.27)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE, 48)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 10)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.SCALE, 1.6)
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 1.0).build());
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
