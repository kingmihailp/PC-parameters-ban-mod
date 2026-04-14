package com.pcban.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server → Client: asks the client to send its hardware info.
 * No payload is needed; the client replies with C2SClientInfoPacket.
 */
public class S2CRequestInfoPacket {

    public S2CRequestInfoPacket() {}

    public static void encode(S2CRequestInfoPacket pkt, FriendlyByteBuf buf) {
        // empty packet
    }

    public static S2CRequestInfoPacket decode(FriendlyByteBuf buf) {
        return new S2CRequestInfoPacket();
    }

    public static void handle(S2CRequestInfoPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> ClientPacketHandler::handleRequestInfo)
        );
        ctx.get().setPacketHandled(true);
    }
}
