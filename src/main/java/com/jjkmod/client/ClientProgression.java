package com.jjkmod.client;

import com.jjkmod.JjkMod;
import com.jjkmod.client.screen.SpinnerScreen;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.core.spin.ProgressionJson;
import com.jjkmod.network.Payloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

/**
 * Client mirror of the server's progression. Read-only: every change goes to the server as a request and comes back
 * as a sync. Nothing here is trusted by the server.
 */
public final class ClientProgression {
    private ClientProgression() {}

    private static ProgressionData data = new ProgressionData();
    private static boolean creative;
    private static boolean synced;
    private static Payloads.EnergySync energy = new Payloads.EnergySync(0, 0, false, false);
    private static Payloads.SpinResult lastResult;
    private static long resultCounter;

    public static ProgressionData data() { return data; }
    public static boolean creative() { return creative; }
    public static boolean synced() { return synced; }
    public static Payloads.EnergySync energy() { return energy; }

    /** Monotonic counter so screens can detect a new result. */
    public static long resultCounter() { return resultCounter; }
    public static Payloads.SpinResult lastResult() { return lastResult; }

    public static Optional<Innate> equipped() {
        InnateRoster r = InnateRoster.defaults();
        if (creative && data.creativeEquipped != null) return r.get(data.creativeEquipped);
        return r.get(data.equipped);
    }

    public static boolean owns(String id) {
        return data.owned.contains(id) || (creative && data.creativeOwned.contains(id));
    }

    // ------------------------------------------------------------------ requests

    public static void requestSpin() { ClientPacketDistributor.sendToServer(new Payloads.SpinRequest()); }
    public static void requestEquip(String id) { ClientPacketDistributor.sendToServer(new Payloads.EquipRequest(id)); }
    public static void requestTarget(String id) { ClientPacketDistributor.sendToServer(new Payloads.TargetRequest(id == null ? "" : id)); }
    public static void sendFocus(boolean focusing) { ClientPacketDistributor.sendToServer(new Payloads.FocusRequest(focusing)); }

    // ------------------------------------------------------------------ handlers

    public static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(Payloads.ProgressionSync.TYPE, ClientProgression::onSync);
        event.register(Payloads.SpinResult.TYPE, ClientProgression::onSpinResult);
        event.register(Payloads.EnergySync.TYPE, ClientProgression::onEnergy);
        event.register(Payloads.TrainingStatus.TYPE, ClientTraining::onStatus);
        event.register(Payloads.VesselEvent.TYPE, (msg, ctx) -> {
            if ("briefing".equals(msg.kind())) Minecraft.getInstance().setScreen(new com.jjkmod.client.screen.VesselBriefingScreen(msg.seconds()));
            else if ("rejection".equals(msg.kind()) && Minecraft.getInstance().screen != null) Minecraft.getInstance().setScreen(null);
        });
        event.register(Payloads.ChallengeStatus.TYPE, (msg, ctx) -> com.jjkmod.client.ClientChallenge.update(msg));
        event.register(Payloads.MissionBoard.TYPE, (msg, ctx) ->
                Minecraft.getInstance().setScreen(new com.jjkmod.client.screen.MissionBoardScreen(msg.data())));
        event.register(Payloads.HardcoreShared.TYPE, (msg, ctx) -> com.jjkmod.JjkModClient.recordSharedHardcore(msg.by()));
        event.register(Payloads.FormSync.TYPE, (msg, ctx) -> com.jjkmod.client.ClientForms.set(msg.entityId(), msg.form()));
        event.register(Payloads.DivineScene.TYPE, (msg, ctx) -> {
            switch (msg.kind()) {
                case "credits_win" -> Minecraft.getInstance().setScreen(new com.jjkmod.client.screen.JujutsuCreditsScreen(true));
                case "credits_wait" -> Minecraft.getInstance().setScreen(new com.jjkmod.client.screen.JujutsuCreditsScreen(false));
                case "hardcore_ok" -> { } // the chat line confirms it
                default -> Minecraft.getInstance().setScreen(new com.jjkmod.client.screen.DivineTokenScreen(msg.kind()));
            }
        });
    }

    private static void onSync(Payloads.ProgressionSync msg, IPayloadContext ctx) {
        try {
            data = ProgressionJson.fromJson(msg.json());
        } catch (ProgressionJson.CorruptProgressionException e) {
            JjkMod.LOGGER.error("Bad progression sync from server: {}", e.getMessage());
            return;
        }
        creative = msg.creative();
        synced = true;
    }

    private static void onSpinResult(Payloads.SpinResult msg, IPayloadContext ctx) {
        lastResult = msg;
        resultCounter++;
    }

    private static void onEnergy(Payloads.EnergySync msg, IPayloadContext ctx) {
        energy = msg;
    }

    /** Called when leaving a world so stale data never leaks into another server's UI. */
    public static void clear() {
        data = new ProgressionData();
        creative = false;
        synced = false;
        energy = new Payloads.EnergySync(0, 0, false, false);
        lastResult = null;
    }

    /** Opens the spinner (used by the menu, the B key flow and the title-screen shortcut). */
    public static void openSpinner(Minecraft mc) {
        mc.setScreen(new SpinnerScreen(mc.screen));
    }
}
