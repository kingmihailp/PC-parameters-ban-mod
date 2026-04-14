package com.pcban.events;

import com.pcban.PCBanMod;
import com.pcban.ban.BanManager;
import com.pcban.ban.PCBanEntry;
import com.pcban.network.PCBanNetwork;
import com.pcban.network.S2CRequestInfoPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerNegotiationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Optional;

/**
 * Handles server-side player login events:
 *  1. On PlayerLoggedInEvent → check nickname ban, then request hardware info.
 *  2. Hardware check happens in C2SClientInfoPacket when info arrives.
 */
public class LoginHandler {

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        String nick = player.getName().getString();
        BanManager mgr = BanManager.getInstance();

        // Ensure bans are loaded (idempotent after first load)
        mgr.load();

        // 1) Nickname check first — instant kick, no round-trip needed
        Optional<PCBanEntry> nickBan = mgr.findBanByNickname(nick);
        if (nickBan.isPresent()) {
            PCBanEntry entry = nickBan.get();
            PCBanMod.LOGGER.info("[PCBan] Kicking '{}' — nickname ban [{}]", nick, entry.getId());
            player.connection.disconnect(Component.literal(buildKickMessage(entry)));
            return;
        }

        // 2) Request hardware info from the client for HWID/PC-name check
        PCBanMod.LOGGER.info("[PCBan] Requesting hardware info from '{}'", nick);
        PCBanNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CRequestInfoPacket());
    }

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
