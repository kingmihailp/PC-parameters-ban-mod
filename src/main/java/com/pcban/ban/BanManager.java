package com.pcban.ban;

import com.google.gson.*;
import com.pcban.PCBanMod;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Singleton that manages PC ban entries.
 * Bans are persisted in config/pcban/bans.json on the server.
 */
public class BanManager {

    private static BanManager instance;

    /** All active ban entries, keyed by their ID */
    private final Map<String, PCBanEntry> bans = new ConcurrentHashMap<>();

    /**
     * Temporary storage of client hardware info received from players.
     * Key = lowercase nickname, Value = client info map.
     */
    private final Map<String, Map<String, String>> pendingClientInfo = new ConcurrentHashMap<>();

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    private BanManager() {}

    public static synchronized BanManager getInstance() {
        if (instance == null) {
            instance = new BanManager();
        }
        return instance;
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    private Path getBanFile() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return Paths.get("config", "pcban", "bans.json");
        return server.getServerDirectory().toPath().resolve("config").resolve("pcban").resolve("bans.json");
    }

    public void load() {
        Path file = getBanFile();
        if (!Files.exists(file)) {
            PCBanMod.LOGGER.info("[PCBan] No ban file found, starting fresh.");
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonArray arr = gson.fromJson(reader, JsonArray.class);
            if (arr == null) return;
            bans.clear();
            for (JsonElement el : arr) {
                JsonObject obj = el.getAsJsonObject();
                PCBanEntry e = new PCBanEntry(
                        getStr(obj, "id"),
                        getStr(obj, "nickname"),
                        getStr(obj, "pcName"),
                        getStr(obj, "hardwareId"),
                        getStr(obj, "osInfo"),
                        getStr(obj, "osUsername"),
                        getStr(obj, "bannedBy"),
                        getStr(obj, "reason"),
                        getLong(obj, "createdAt"),
                        getLong(obj, "expiresAt")
                );
                bans.put(e.getId(), e);
            }
            PCBanMod.LOGGER.info("[PCBan] Loaded {} ban(s).", bans.size());
        } catch (Exception ex) {
            PCBanMod.LOGGER.error("[PCBan] Failed to load bans: {}", ex.getMessage());
        }
    }

    public void save() {
        Path file = getBanFile();
        try {
            Files.createDirectories(file.getParent());
            JsonArray arr = new JsonArray();
            for (PCBanEntry e : bans.values()) {
                JsonObject obj = new JsonObject();
                obj.addProperty("id",         e.getId());
                obj.addProperty("nickname",   e.getNickname());
                obj.addProperty("pcName",     e.getPcName());
                obj.addProperty("hardwareId", e.getHardwareId());
                obj.addProperty("osInfo",     e.getOsInfo());
                obj.addProperty("osUsername", e.getOsUsername());
                obj.addProperty("bannedBy",   e.getBannedBy());
                obj.addProperty("reason",     e.getReason());
                obj.addProperty("createdAt",  e.getCreatedAt());
                obj.addProperty("expiresAt",  e.getExpiresAt());
                arr.add(obj);
            }
            try (Writer writer = Files.newBufferedWriter(file)) {
                gson.toJson(arr, writer);
            }
        } catch (Exception ex) {
            PCBanMod.LOGGER.error("[PCBan] Failed to save bans: {}", ex.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    public void addBan(PCBanEntry entry) {
        bans.put(entry.getId(), entry);
        save();
    }

    /**
     * Remove all bans that mention the given nickname (case-insensitive).
     * Returns the number of bans removed.
     */
    public int removeBansByNickname(String nickname) {
        List<String> toRemove = bans.entrySet().stream()
                .filter(e -> nickname.equalsIgnoreCase(e.getValue().getNickname()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        toRemove.forEach(bans::remove);
        if (!toRemove.isEmpty()) save();
        return toRemove.size();
    }

    /** Remove a specific ban by its short ID. Returns true if found and removed. */
    public boolean removeBanById(String id) {
        if (bans.remove(id) != null) {
            save();
            return true;
        }
        return false;
    }

    public Collection<PCBanEntry> getAllBans() {
        return Collections.unmodifiableCollection(bans.values());
    }

    /** Returns active (non-expired) bans only */
    public List<PCBanEntry> getActiveBans() {
        return bans.values().stream()
                .filter(e -> !e.isExpired())
                .collect(Collectors.toList());
    }

    // -------------------------------------------------------------------------
    // Check helpers
    // -------------------------------------------------------------------------

    /**
     * Find the first active ban matching the player's nickname.
     */
    public Optional<PCBanEntry> findBanByNickname(String nickname) {
        return bans.values().stream()
                .filter(e -> !e.isExpired() && e.matchesNickname(nickname))
                .findFirst();
    }

    /**
     * Find the first active ban matching PC name or hardware ID.
     */
    public Optional<PCBanEntry> findBanByHardware(String pcName, String hwid) {
        return bans.values().stream()
                .filter(e -> !e.isExpired())
                .filter(e -> e.matchesPcName(pcName) || e.matchesHwid(hwid))
                .findFirst();
    }

    // -------------------------------------------------------------------------
    // Pending client info (for deferred hardware checks on login)
    // -------------------------------------------------------------------------

    public void storePendingInfo(String nickname, Map<String, String> info) {
        pendingClientInfo.put(nickname.toLowerCase(), info);
    }

    public Map<String, String> getPendingInfo(String nickname) {
        return pendingClientInfo.get(nickname.toLowerCase());
    }

    public void clearPendingInfo(String nickname) {
        pendingClientInfo.remove(nickname.toLowerCase());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String getStr(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el == null || el.isJsonNull()) ? null : el.getAsString();
    }

    private static long getLong(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el == null || el.isJsonNull()) ? -1L : el.getAsLong();
    }
}
