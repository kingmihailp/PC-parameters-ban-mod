package com.pcban.events;

import com.pcban.PCBanMod;
import com.pcban.ban.BanManager;
import com.pcban.ban.PCBanEntry;
import com.pcban.network.PCBanNetwork;
import com.pcban.network.S2CRequestInfoPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles server-side player lifecycle events for the PC ban system.
 *
 * Flow for a connecting player:
 *   1. PlayerLoggedInEvent  → nickname ban check (instant), then send S2CRequestInfoPacket
 *   2. C2SClientInfoPacket  → hardware check (fires when client responds)
 *   3. ServerTickEvent      → timeout: if no response in HWID_TIMEOUT_TICKS, client
 *                             has no mod installed — skip hardware check and log it
 *   4. PlayerLoggedOutEvent → clean up pending state
 */
public class LoginHandler {

    /**
     * How many server ticks to wait for a hardware-info response before giving up.
     * 100 ticks = 5 seconds. Clients without the mod will never respond.
     */
    private static final int HWID_TIMEOUT_TICKS = 100;

    /**
     * Tracks players that have been sent a hardware-info request but haven't responded yet.
     * Key = lowercase nickname, Value = tick timestamp when the request was sent.
     */
    private static final Map<String, Long> pendingHwidCheck = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Login
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        String nick = player.getName().getString();
        BanManager mgr = BanManager.getInstance();
        mgr.load(); // idempotent after first call

        // 1) Immediate nickname ban check — no network round-trip needed
        Optional<PCBanEntry> nickBan = mgr.findBanByNickname(nick);
        if (nickBan.isPresent()) {
            PCBanEntry entry = nickBan.get();
            PCBanMod.LOGGER.info("[PCBan] Kicking '{}' — nickname ban [{}]", nick, entry.getId());
            player.connection.disconnect(Component.literal(buildKickMessage(entry)));
            return;
        }

        // 2) Send hardware-info request to the client
        //    Clients without the mod will receive an unknown channel packet and ignore it.
        //    The timeout handler below will clean up after HWID_TIMEOUT_TICKS.
        PCBanMod.LOGGER.info("[PCBan] Requesting hardware info from '{}'", nick);
        pendingHwidCheck.put(nick.toLowerCase(), getCurrentTick(player.getServer()));
        PCBanNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CRequestInfoPacket());
    }

    // -------------------------------------------------------------------------
    // Timeout watcher — runs every server tick
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (pendingHwidCheck.isEmpty()) return;

        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        long currentTick = server.getTickCount();
        Iterator<Map.Entry<String, Long>> it = pendingHwidCheck.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            String nick = entry.getKey();
            long sentAt = entry.getValue();

            if (currentTick - sentAt >= HWID_TIMEOUT_TICKS) {
                it.remove();
                // Player didn't respond — they don't have the mod installed
                PCBanMod.LOGGER.info(
                        "[PCBan] '{}' did not respond to HWID request (no client mod). "
                        + "Hardware bans will not apply to this session.", nick);
            }
        }
    }

    // -------------------------------------------------------------------------
    // Logout — clean up all state for the leaving player
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        String nick = player.getName().getString();
        pendingHwidCheck.remove(nick.toLowerCase());
        BanManager.getInstance().clearPendingInfo(nick);
    }

    // -------------------------------------------------------------------------
    // Package-level: called by C2SClientInfoPacket when response arrives
    // -------------------------------------------------------------------------

    /**
     * Mark that a HWID response was received — cancels the timeout for this player.
     */
    public static void markHwidReceived(String nickname) {
        pendingHwidCheck.remove(nickname.toLowerCase());
    }

    // -------------------------------------------------------------------------

    private static long getCurrentTick(MinecraftServer server) {
        return server != null ? server.getTickCount() : 0L;
    }

    public static String buildKickMessage(PCBanEntry entry) {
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

    public static String formatSeconds(long secs) {
        if (secs <= 0) return "истёк";
        long d = secs / 86400, h = (secs % 86400) / 3600, m = (secs % 3600) / 60, s = secs % 60;
        if (d > 0) return d + "д " + h + "ч";
        if (h > 0) return h + "ч " + m + "м";
        if (m > 0) return m + "м " + s + "с";
        return secs + "с";
    }
}
