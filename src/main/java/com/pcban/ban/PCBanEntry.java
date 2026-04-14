package com.pcban.ban;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a single PC ban entry stored on the server.
 * Each entry can match a player by nickname, PC name, and/or hardware ID.
 */
public class PCBanEntry {

    /** Unique ban ID */
    private final String id;

    /** Minecraft nickname that was banned (may be null if banning by hw only) */
    private String nickname;

    /** PC/computer name collected from the client */
    private String pcName;

    /** Hardware fingerprint (MD5 of OS+hostname+username) */
    private String hardwareId;

    /** Operating system info string */
    private String osInfo;

    /** OS username of the banned player */
    private String osUsername;

    /** Admin who issued the ban */
    private final String bannedBy;

    /** Reason for the ban */
    private String reason;

    /** Unix timestamp (seconds) when the ban was created */
    private final long createdAt;

    /** Unix timestamp (seconds) when the ban expires; -1 = permanent */
    private long expiresAt;

    public PCBanEntry(String nickname, String pcName, String hardwareId,
                      String osInfo, String osUsername,
                      String bannedBy, String reason, long expiresAt) {
        this.id = UUID.randomUUID().toString().substring(0, 8);
        this.nickname = nickname;
        this.pcName = pcName;
        this.hardwareId = hardwareId;
        this.osInfo = osInfo;
        this.osUsername = osUsername;
        this.bannedBy = bannedBy;
        this.reason = reason;
        this.createdAt = Instant.now().getEpochSecond();
        this.expiresAt = expiresAt;
    }

    /** Used for deserialization from JSON */
    public PCBanEntry(String id, String nickname, String pcName, String hardwareId,
                      String osInfo, String osUsername,
                      String bannedBy, String reason, long createdAt, long expiresAt) {
        this.id = id;
        this.nickname = nickname;
        this.pcName = pcName;
        this.hardwareId = hardwareId;
        this.osInfo = osInfo;
        this.osUsername = osUsername;
        this.bannedBy = bannedBy;
        this.reason = reason;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return expiresAt != -1 && Instant.now().getEpochSecond() > expiresAt;
    }

    /** Returns true if this entry matches by nickname (case-insensitive) */
    public boolean matchesNickname(String nick) {
        return nickname != null && nickname.equalsIgnoreCase(nick);
    }

    /** Returns true if this entry matches by PC name (case-insensitive) */
    public boolean matchesPcName(String name) {
        return pcName != null && !pcName.isEmpty() && pcName.equalsIgnoreCase(name);
    }

    /** Returns true if this entry matches by hardware ID */
    public boolean matchesHwid(String hwid) {
        return hardwareId != null && !hardwareId.isEmpty() && hardwareId.equalsIgnoreCase(hwid);
    }

    public String getId()         { return id; }
    public String getNickname()   { return nickname; }
    public String getPcName()     { return pcName; }
    public String getHardwareId() { return hardwareId; }
    public String getOsInfo()     { return osInfo; }
    public String getOsUsername() { return osUsername; }
    public String getBannedBy()   { return bannedBy; }
    public String getReason()     { return reason; }
    public long   getCreatedAt()  { return createdAt; }
    public long   getExpiresAt()  { return expiresAt; }

    public void setNickname(String v)   { this.nickname = v; }
    public void setPcName(String v)     { this.pcName = v; }
    public void setHardwareId(String v) { this.hardwareId = v; }
    public void setOsInfo(String v)     { this.osInfo = v; }
    public void setOsUsername(String v) { this.osUsername = v; }
    public void setReason(String v)     { this.reason = v; }
    public void setExpiresAt(long v)    { this.expiresAt = v; }

    @Override
    public String toString() {
        return String.format("[%s] nick=%s pc=%s hwid=%s by=%s reason=%s",
                id, nickname, pcName, hardwareId, bannedBy, reason);
    }
}
