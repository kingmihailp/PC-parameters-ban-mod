package com.pcban.network;

import com.pcban.util.SystemInfoCollector;

import java.util.Map;

/**
 * Client-side only handler for incoming server packets.
 * Kept in a separate class to avoid loading client classes on the server.
 */
public class ClientPacketHandler {

    /**
     * Called when the server sends S2CRequestInfoPacket.
     * Collects hardware info and sends it back.
     */
    public static void handleRequestInfo() {
        Map<String, String> info = SystemInfoCollector.collect();
        PCBanNetwork.CHANNEL.sendToServer(new C2SClientInfoPacket(info));
    }
}
