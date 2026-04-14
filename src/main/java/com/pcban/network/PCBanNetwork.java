package com.pcban.network;

import com.pcban.PCBanMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class PCBanNetwork {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PCBanMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    public static void register() {
        // Server → Client: request hardware info from the newly connected player
        CHANNEL.registerMessage(
                packetId++,
                S2CRequestInfoPacket.class,
                S2CRequestInfoPacket::encode,
                S2CRequestInfoPacket::decode,
                S2CRequestInfoPacket::handle
        );

        // Client → Server: send hardware info back
        CHANNEL.registerMessage(
                packetId++,
                C2SClientInfoPacket.class,
                C2SClientInfoPacket::encode,
                C2SClientInfoPacket::decode,
                C2SClientInfoPacket::handle
        );
    }
}
