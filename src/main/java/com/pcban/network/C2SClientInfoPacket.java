package com.pcban.network;

import com.pcban.PCBanMod;
import com.pcban.ban.BanManager;
import com.pcban.ban.PCBanEntry;
import com.pcban.events.LoginHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Client → Server: delivers the client's hardware info so the server can
 * verify the player against the PC-ban list.
 */
public class C2SClientInfoPacket {

    private final Map<String, String> info;

    public C2SClientInfoPacket(Map<String, String> info) {
        this.info = info;
    }

    // -------------------------------------------------------------------------
    // Serialization
    // -------------------------------------------------------------------------

    public static void encode(C2SClientInfoPacket pkt, FriendlyByteBuf buf) {
        buf.writeVarInt(pkt.info.size());
        for (Map.Entry<String, String> e : pkt.info.entrySet()) {
            buf.writeUtf(e.getKey());
            buf.writeUtf(e.getValue() != null ? e.getValue() : "");
        }
    }

    public static C2SClientInfoPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(256);
            String val = buf.readUtf(512);
            map.put(key, val);
        }
        return new C2SClientInfoPacket(map);
    }

    // -------------------------------------------------------------------------
    // Server-side handling
    // -------------------------------------------------------------------------

    public static void handle(C2SClientInfoPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            String nick  = player.getName().getString();
            String pcName = pkt.info.getOrDefault("pc_name",    "Unknown");
            String hwid   = pkt.info.getOrDefault("hardware_id","Unknown");
            String osInfo = pkt.info.getOrDefault("os_name",    "Unknown")
                    + " " + pkt.info.getOrDefault("os_version", "");
            String osUser = pkt.info.getOrDefault("user_name",  "Unknown");

            PCBanMod.LOGGER.info("[PCBan] Received info from '{}': pc={} hwid={} os={} user={}",
                    nick, pcName, hwid, osInfo, osUser);

            // Cancel the "no-response" timeout — client does have the mod
            LoginHandler.markHwidReceived(nick);

            // Store info so admins can look it up later (/pcban info)
            BanManager.getInstance().storePendingInfo(nick, pkt.info);

            // Check hardware ban
            Optional<PCBanEntry> ban = BanManager.getInstance().findBanByHardware(pcName, hwid);
            if (ban.isPresent()) {
                PCBanEntry entry = ban.get();
                PCBanMod.LOGGER.info("[PCBan] Kicking '{}' — matched hw ban [{}]", nick, entry.getId());
                player.connection.disconnect(Component.literal(LoginHandler.buildKickMessage(entry)));
            }
        });
        ctx.get().setPacketHandled(true);
    }

}
