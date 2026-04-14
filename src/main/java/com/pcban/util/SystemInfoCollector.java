package com.pcban.util;

import java.net.InetAddress;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Collects hardware and OS information from the local (client) machine.
 * All collection happens client-side and is transmitted to the server.
 */
public class SystemInfoCollector {

    /**
     * Gather system info and return it as a flat string map.
     * Keys: pc_name, os_name, os_version, os_arch, user_name, hardware_id
     */
    public static Map<String, String> collect() {
        Map<String, String> info = new LinkedHashMap<>();

        String pcName = getPcName();
        String osName    = System.getProperty("os.name",    "Unknown");
        String osVersion = System.getProperty("os.version", "Unknown");
        String osArch    = System.getProperty("os.arch",    "Unknown");
        String userName  = System.getProperty("user.name",  "Unknown");

        info.put("pc_name",     pcName);
        info.put("os_name",     osName);
        info.put("os_version",  osVersion);
        info.put("os_arch",     osArch);
        info.put("user_name",   userName);
        info.put("hardware_id", generateHwid(pcName, osName, osVersion, userName));

        return info;
    }

    // -------------------------------------------------------------------------

    private static String getPcName() {
        // Windows
        String name = System.getenv("COMPUTERNAME");
        if (isValid(name)) return name;

        // Linux / macOS
        name = System.getenv("HOSTNAME");
        if (isValid(name)) return name;

        // Java fallback
        try {
            name = InetAddress.getLocalHost().getHostName();
            if (isValid(name)) return name;
        } catch (Exception ignored) {}

        return "Unknown";
    }

    /**
     * Deterministic hardware fingerprint built from stable system properties.
     * Result is a 32-char hex MD5 string.
     */
    public static String generateHwid(String pcName, String osName, String osVersion, String userName) {
        String raw = pcName + "|" + osName + "|" + osVersion + "|" + userName
                + "|" + System.getProperty("user.home", "");
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(raw.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    private static boolean isValid(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
