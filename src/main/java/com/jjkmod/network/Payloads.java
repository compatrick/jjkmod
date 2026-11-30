package com.jjkmod.network;

import com.jjkmod.JjkMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * All network messages. Client-to-server messages are requests; the server validates everything
 * (ownership, mode, rate) and answers with authoritative state (spec section 20).
 */
public final class Payloads {
    private Payloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(JjkMod.MODID, path));
    }

    // ------------------------------------------------------------------ client -> server

    /** Ask the server for one free spin. */
    public record SpinRequest() implements CustomPacketPayload {
        public static final Type<SpinRequest> TYPE = typeOf("spin");
        public static final StreamCodec<ByteBuf, SpinRequest> CODEC = StreamCodec.unit(new SpinRequest());
        @Override public Type<SpinRequest> type() { return TYPE; }
    }

    /** Ask to equip an innate from the collection. */
    public record EquipRequest(String innateId) implements CustomPacketPayload {
        public static final Type<EquipRequest> TYPE = typeOf("equip");
        public static final StreamCodec<ByteBuf, EquipRequest> CODEC =
                ByteBufCodecs.stringUtf8(128).map(EquipRequest::new, EquipRequest::innateId);
        @Override public Type<EquipRequest> type() { return TYPE; }
    }

    /** Set the preferred Special Grade for hard pity; empty string clears it. */
    public record TargetRequest(String innateId) implements CustomPacketPayload {
        public static final Type<TargetRequest> TYPE = typeOf("pity_target");
        public static final StreamCodec<ByteBuf, TargetRequest> CODEC =
                ByteBufCodecs.stringUtf8(128).map(TargetRequest::new, TargetRequest::innateId);
        @Override public Type<TargetRequest> type() { return TYPE; }
    }

    /** Focused-recharge input state (gesture or held key). The server still checks the player is standing still. */
    public record FocusRequest(boolean focusing) implements CustomPacketPayload {
        public static final Type<FocusRequest> TYPE = typeOf("focus");
        public static final StreamCodec<ByteBuf, FocusRequest> CODEC =
                ByteBufCodecs.BOOL.map(FocusRequest::new, FocusRequest::focusing);
        @Override public Type<FocusRequest> type() { return TYPE; }
    }

    // ------------------------------------------------------------------ server -> client

    /** Full progression snapshot (the player's own data only). */
    public record ProgressionSync(String json, boolean creative) implements CustomPacketPayload {
        public static final Type<ProgressionSync> TYPE = typeOf("progression");
        public static final StreamCodec<ByteBuf, ProgressionSync> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(262144), ProgressionSync::json,
                ByteBufCodecs.BOOL, ProgressionSync::creative,
                ProgressionSync::new);
        @Override public Type<ProgressionSync> type() { return TYPE; }
    }

    /** Result of a spin, for the reveal animation. */
    public record SpinResult(String innateId, boolean isNew, boolean creative, int pityAfter, boolean hardPity)
            implements CustomPacketPayload {
        public static final Type<SpinResult> TYPE = typeOf("spin_result");
        public static final StreamCodec<ByteBuf, SpinResult> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(128), SpinResult::innateId,
                ByteBufCodecs.BOOL, SpinResult::isNew,
                ByteBufCodecs.BOOL, SpinResult::creative,
                ByteBufCodecs.VAR_INT, SpinResult::pityAfter,
                ByteBufCodecs.BOOL, SpinResult::hardPity,
                SpinResult::new);
        @Override public Type<SpinResult> type() { return TYPE; }
    }

    /** Cursed energy for the HUD. */
    public record EnergySync(float energy, float max, boolean infinite, boolean focused) implements CustomPacketPayload {
        public static final Type<EnergySync> TYPE = typeOf("energy");
        public static final StreamCodec<ByteBuf, EnergySync> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, EnergySync::energy,
                ByteBufCodecs.FLOAT, EnergySync::max,
                ByteBufCodecs.BOOL, EnergySync::infinite,
                ByteBufCodecs.BOOL, EnergySync::focused,
                EnergySync::new);
        @Override public Type<EnergySync> type() { return TYPE; }
    }
}
