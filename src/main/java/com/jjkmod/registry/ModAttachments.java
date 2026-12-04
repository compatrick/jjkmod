package com.jjkmod.registry;

import com.jjkmod.JjkMod;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Player data attachments. Progression is stored as versioned JSON (see {@link ProgressionJson}) inside the player's
 * save, copied on death, and only ever modified on the server.
 */
public final class ModAttachments {
    private ModAttachments() {}

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkMod.MODID);

    /**
     * Decoding failures surface as a codec error: NeoForge then logs it and uses a fresh profile instead of crashing.
     * That fresh profile would overwrite the original on the next save, so the original JSON is written to the log
     * in full first, letting an admin restore it.
     */
    public static final MapCodec<ProgressionData> PROGRESSION_CODEC = Codec.STRING
            .comapFlatMap(ModAttachments::decode, ProgressionJson::toJson)
            .fieldOf("json");

    public static final Supplier<AttachmentType<ProgressionData>> PROGRESSION = TYPES.register("progression",
            () -> AttachmentType.builder(ProgressionData::new).serialize(PROGRESSION_CODEC).copyOnDeath().build());

    /**
     * Where to send a player back to after training (JSON of ReturnSnapshot; "" when not training). Persisted so a
     * crash or disconnect during training still restores the player on next login.
     */
    public static final Supplier<AttachmentType<String>> TRAINING_RETURN = TYPES.register("training_return",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING.fieldOf("json"), s -> !s.isEmpty()).build());

    /**
     * The last form ("" = human) broadcast to clients for this player (server side), mirrored from
     * {@link ProgressionData#form} every tick; a change sends {@code Payloads.FormSync} to nearby players so they can draw
     * the form's model (e.g. the Full God's halo). Not saved: it is derived state. Not NeoForge-synced either: the
     * mod's own payload is only sent to clients that have the channel.
     */
    public static final Supplier<AttachmentType<String>> VISIBLE_FORM = TYPES.register("visible_form",
            () -> AttachmentType.builder(() -> "").build());

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    private static DataResult<ProgressionData> decode(String json) {
        try {
            return DataResult.success(ProgressionJson.fromJson(json));
        } catch (ProgressionJson.CorruptProgressionException e) {
            JjkMod.LOGGER.error("Corrupt Jujutsu progression data ({}). Original data for manual recovery: {}",
                    e.getMessage(), json);
            return DataResult.error(() -> "Corrupt jjkmod progression: " + e.getMessage());
        }
    }
}
