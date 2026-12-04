package com.jjkmod.server;

import com.jjkmod.JjkMod;
import com.jjkmod.core.voice.VoiceLines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plays voice lines (spec 19). A line plays only when its recording is installed in the mod
 * ({@code assets/jjkmod/sounds/voice/<id>.ogg} or numbered takes {@code <id>_1.ogg}...), which the server can see
 * because it runs the same jar; otherwise nothing is played and the on-screen text carries the moment alone.
 * The sound is heard by everyone nearby, with a subtitle (from sounds.json) for accessibility.
 */
public final class ServerVoice {
    private ServerVoice() {}

    private static final Map<String, Boolean> INSTALLED = new ConcurrentHashMap<>();

    public static boolean installed(String id) {
        return INSTALLED.computeIfAbsent(id, k ->
                ServerVoice.class.getResource("/assets/jjkmod/sounds/voice/" + k + ".ogg") != null
                        || ServerVoice.class.getResource("/assets/jjkmod/sounds/voice/" + k + "_1.ogg") != null);
    }

    /** Plays the line at the player if it exists and is recorded. Returns whether it played. */
    public static boolean play(ServerPlayer p, String id) {
        if (id == null || VoiceLines.defaults().get(id).isEmpty()) {
            JjkMod.LOGGER.warn("Unknown voice line {}", id);
            return false;
        }
        if (!installed(id)) return false;
        Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(JjkMod.MODID, "voice." + id)));
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), sound, SoundSource.VOICE, 1.0f, 1.0f);
        return true;
    }

    /** A domain's call: its own recording if there is one, else the generic "Domain Expansion." */
    public static boolean playDomain(ServerPlayer p, String domainId) {
        return play(p, VoiceLines.domainLine(domainId, ServerVoice::installed));
    }
}
