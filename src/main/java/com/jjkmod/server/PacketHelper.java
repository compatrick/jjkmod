package com.jjkmod.server;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-to-client sends, only to clients that negotiated the mod's channel (D-028). */
public final class PacketHelper {
    private PacketHelper() {}

    public static void send(ServerPlayer p, CustomPacketPayload payload) {
        if (p.connection != null && p.connection.hasChannel(payload)) {
            PacketDistributor.sendToPlayer(p, payload);
        }
    }
}
