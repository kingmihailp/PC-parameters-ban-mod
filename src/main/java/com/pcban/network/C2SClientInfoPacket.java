package com.pcban.network;

import com.pcban.PCBanMod;
import com.pcban.ban.BanManager;
import com.pcban.ban.PCBanEntry;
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

            // Store info so admins can look it up later
            BanManager.getInstance().storePendingInfo(nick, pkt.info);

            // Check hardware ban
            Optional<PCBanEntry> ban = BanManager.getInstance().findBanByHardware(pcName, hwid);
            if (ban.isPresent()) {
                PCBanEntry entry = ban.get();
                String msg = buildKickMessage(entry);
                PCBanMod.LOGGER.info("[PCBan] Kicking '{}' — matched hw ban [{}]", nick, entry.getId());
                player.connection.disconnect(Component.literal(msg));
            }
        });
        ctx.get().setPacketHandled(true);
    }

    // -------------------------------------------------------------------------

    private static String buildKickMessage(PCBanEntry entry) {
        StringBuilder sb = new StringBuilder();
        sb.append("§c§lВы заблокированы на этом сервере!\n\n");
        sb.append("§7Причина: §f").append(entry.getReason() != null ? entry.getReason() : "Не указана").append("\n");
        sb.append("§7Заблокировал: §f").append(entry.getBannedBy()).append("\n");
        sb.append("§7ID блокировки: §f").append(entry.getId()).append("\n");
        if (entry.getExpiresAt() == -1) {
            sb.append("§7Срок: §cПостоянная блокировка");
        } else {
            long secs = entry.getExpiresAt() - (System.currentTimeMillis() / 1000);
            sb.append("§7Истекает через: §e").append(formatSeconds(secs));
        }
        return sb.toString();
    }

    private static String formatSeconds(long secs) {
        if (secs <= 0) return "истёк";
        long d = secs / 86400, h = (secs % 86400) / 3600, m = (secs % 3600) / 60, s = secs % 60;
        if (d > 0) return d + "д " + h + "ч";
        if (h > 0) return h + "ч " + m + "м";
        if (m > 0) return m + "м " + s + "с";
        return secs + "с";
    }
}
