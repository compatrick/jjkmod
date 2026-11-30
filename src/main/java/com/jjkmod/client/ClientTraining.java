package com.jjkmod.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jjkmod.network.Payloads;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client view of the current training session (display only; the server decides everything). */
public final class ClientTraining {
    private ClientTraining() {}

    private static JsonObject status;
    private static Component lastMessage;
    private static long sessionCounter;
    private static boolean lastCombatCompleted;

    public static boolean active() { return status != null; }
    public static JsonObject status() { return status; }
    public static Component lastMessage() { return lastMessage; }
    /** Increments every time a session ends. */
    public static long sessionCounter() { return sessionCounter; }
    /** Whether the most recently ended session was a completed combat drill (onboarding stage 6). */
    public static boolean lastCombatCompleted() { return lastCombatCompleted; }

    public static void requestPreview(String techniqueId) {
        ClientPacketDistributor.sendToServer(new Payloads.TrainingRequest("preview", techniqueId));
    }

    public static void requestCombat() {
        ClientPacketDistributor.sendToServer(new Payloads.TrainingRequest("combat", ""));
    }

    public static void requestLeave() {
        ClientPacketDistributor.sendToServer(new Payloads.TrainingRequest("leave", ""));
    }

    public static void onStatus(Payloads.TrainingStatus msg, IPayloadContext ctx) {
        if (!msg.active()) {
            if (status != null) {
                lastCombatCompleted = "COMBAT".equals(str("kind")) && "COMPLETE".equals(str("phase"));
                sessionCounter++;
            }
            status = null;
            return;
        }
        status = JsonParser.parseString(msg.json()).getAsJsonObject();
        if (status.has("messageKey")) {
            var args = status.getAsJsonArray("messageArgs");
            Object[] a = new Object[args == null ? 0 : args.size()];
            for (int i = 0; i < a.length; i++) a[i] = args.get(i).getAsString();
            lastMessage = Component.translatable(status.get("messageKey").getAsString(), a);
        }
    }

    public static String str(String key) {
        if (status == null) return "";
        JsonElement e = status.get(key);
        return e == null ? "" : e.getAsString();
    }

    public static int num(String key) {
        if (status == null) return 0;
        JsonElement e = status.get(key);
        return e == null ? 0 : e.getAsInt();
    }

    public static void clear() {
        status = null;
        lastMessage = null;
    }
}
