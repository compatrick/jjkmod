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

    /** Cast a universal technique (gesture, menu or V key: same server validation for all). */
    public record CastRequest(String techniqueId) implements CustomPacketPayload {
        public static final Type<CastRequest> TYPE = typeOf("cast");
        public static final StreamCodec<ByteBuf, CastRequest> CODEC =
                ByteBufCodecs.stringUtf8(128).map(CastRequest::new, CastRequest::techniqueId);
        @Override public Type<CastRequest> type() { return TYPE; }
    }

    /** Training ground control: action "preview" (guide practice of techniqueId), "combat" (onboarding drill), "leave". */
    public record TrainingRequest(String action, String techniqueId) implements CustomPacketPayload {
        public static final Type<TrainingRequest> TYPE = typeOf("training");
        public static final StreamCodec<ByteBuf, TrainingRequest> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), TrainingRequest::action,
                ByteBufCodecs.stringUtf8(128), TrainingRequest::techniqueId,
                TrainingRequest::new);
        @Override public Type<TrainingRequest> type() { return TYPE; }
    }

    /** Onboarding stage 4: spend a little energy on a harmless demonstration pulse. */
    public record TutorialPulse() implements CustomPacketPayload {
        public static final Type<TutorialPulse> TYPE = typeOf("tutorial_pulse");
        public static final StreamCodec<ByteBuf, TutorialPulse> CODEC = StreamCodec.unit(new TutorialPulse());
        @Override public Type<TutorialPulse> type() { return TYPE; }
    }

    /**
     * Innate ability / trait requests: "cast" (ability id), "channel" (God: innate id), "set_copy" (ability id),
     * "restriction" (toggle Heavenly Restriction), "awaken" (Creative: God/Fox), "innate_tutorial".
     */
    public record AbilityRequest(String action, String arg) implements CustomPacketPayload {
        public static final Type<AbilityRequest> TYPE = typeOf("ability");
        public static final StreamCodec<ByteBuf, AbilityRequest> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), AbilityRequest::action,
                ByteBufCodecs.stringUtf8(160), AbilityRequest::arg,
                AbilityRequest::new);
        @Override public Type<AbilityRequest> type() { return TYPE; }
    }

    // ------------------------------------------------------------------ server -> client

    /** Challenge HUD: kind toji|purple|mahoraga|none, stage name, a = seconds left (-1 none) or charge %, b = boss health %. */
    public record ChallengeStatus(String kind, String stage, int a, int b) implements CustomPacketPayload {
        public static final Type<ChallengeStatus> TYPE = typeOf("challenge_status");
        public static final StreamCodec<ByteBuf, ChallengeStatus> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), ChallengeStatus::kind,
                ByteBufCodecs.stringUtf8(96), ChallengeStatus::stage,
                ByteBufCodecs.VAR_INT, ChallengeStatus::a,
                ByteBufCodecs.VAR_INT, ChallengeStatus::b,
                ChallengeStatus::new);
        @Override public Type<ChallengeStatus> type() { return TYPE; }
    }

    /** Opens the mission board: "grade:secondsUntilReady" entries, comma separated. */
    public record MissionBoard(String data) implements CustomPacketPayload {
        public static final Type<MissionBoard> TYPE = typeOf("mission_board");
        public static final StreamCodec<ByteBuf, MissionBoard> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(1024), MissionBoard::data, MissionBoard::new);
        @Override public Type<MissionBoard> type() { return TYPE; }
    }

    /** Vessel UI events: "briefing" (before a first eat), "rejection" (countdown seconds), "extracted", "failed". */
    public record VesselEvent(String kind, int seconds) implements CustomPacketPayload {
        public static final Type<VesselEvent> TYPE = typeOf("vessel_event");
        public static final StreamCodec<ByteBuf, VesselEvent> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), VesselEvent::kind,
                ByteBufCodecs.VAR_INT, VesselEvent::seconds,
                VesselEvent::new);
        @Override public Type<VesselEvent> type() { return TYPE; }
    }

    /** Another (or this) player's current form, for drawing form models such as the Full God's regalia ("" = human). */
    public record FormSync(int entityId, String form) implements CustomPacketPayload {
        public static final Type<FormSync> TYPE = typeOf("form");
        public static final StreamCodec<ByteBuf, FormSync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, FormSync::entityId,
                ByteBufCodecs.stringUtf8(32), FormSync::form,
                FormSync::new);
        @Override public Type<FormSync> type() { return TYPE; }
    }

    /** Hardcore was unlocked on this server by {@code by}: every player gets it (D-093); the client records it locally. */
    public record HardcoreShared(String by) implements CustomPacketPayload {
        public static final Type<HardcoreShared> TYPE = typeOf("hardcore_shared");
        public static final StreamCodec<ByteBuf, HardcoreShared> CODEC =
                ByteBufCodecs.stringUtf8(64).map(HardcoreShared::new, HardcoreShared::by);
        @Override public Type<HardcoreShared> type() { return TYPE; }
    }

    /** Divine Token scene: "awaken" ("You have awakened me.") or "reject" ("So you do not choose me."). */
    public record DivineScene(String kind) implements CustomPacketPayload {
        public static final Type<DivineScene> TYPE = typeOf("divine_scene");
        public static final StreamCodec<ByteBuf, DivineScene> CODEC =
                ByteBufCodecs.stringUtf8(16).map(DivineScene::new, DivineScene::kind);
        @Override public Type<DivineScene> type() { return TYPE; }
    }

    /** Training session status (JSON) for the training HUD; active=false means the session ended. */
    public record TrainingStatus(String json, boolean active) implements CustomPacketPayload {
        public static final Type<TrainingStatus> TYPE = typeOf("training_status");
        public static final StreamCodec<ByteBuf, TrainingStatus> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(8192), TrainingStatus::json,
                ByteBufCodecs.BOOL, TrainingStatus::active,
                TrainingStatus::new);
        @Override public Type<TrainingStatus> type() { return TYPE; }
    }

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
