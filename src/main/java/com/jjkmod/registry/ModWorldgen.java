package com.jjkmod.registry;

import com.jjkmod.JjkMod;
import com.jjkmod.content.world.JjkPiece;
import com.jjkmod.content.world.JjkStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Structure type and piece type (spec 17). The structures themselves are datapack JSON under data/jjkmod/worldgen. */
public final class ModWorldgen {
    private ModWorldgen() {}

    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, JjkMod.MODID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, JjkMod.MODID);

    public static final DeferredHolder<StructureType<?>, StructureType<JjkStructure>> JJK_STRUCTURE =
            TYPES.register("blueprint", () -> () -> JjkStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> JJK_PIECE =
            PIECES.register("blueprint", () -> (StructurePieceType.ContextlessType) JjkPiece::new);

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        PIECES.register(modBus);
    }
}
