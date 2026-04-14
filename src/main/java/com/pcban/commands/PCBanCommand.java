package com.pcban.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.pcban.ban.BanManager;
import com.pcban.ban.PCBanEntry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.util.*;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Registers the /pcban command tree.
 *
 * Usage:
 *   /pcban <player> [reason]            — full ban (nick + pcname + hwid) of online player
 *   /pcban add nick <value> [reason]    — ban by nickname only
 *   /pcban add pc   <value> [reason]    — ban by PC name only
 *   /pcban add hwid <value> [reason]    — ban by hardware ID only
 *   /pcban remove <id>                  — remove ban by short ID
 *   /pcban list [page]                  — paginated list of active bans
 *   /pcban info <player>                — display stored PC info of an online player
 */
public class PCBanCommand {

    private static final int PAGE_SIZE = 8;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
            literal("pcban")
                .requires(src -> src.hasPermission(2))  // OP level 2+

                // /pcban <player> [reason]
                .then(argument("player", StringArgumentType.word())
                    .executes(ctx -> banPlayer(ctx, StringArgumentType.getString(ctx, "player"), "Не указана"))
                    .then(argument("reason", StringArgumentType.greedyString())
                        .executes(ctx -> banPlayer(ctx,
                                StringArgumentType.getString(ctx, "player"),
                                StringArgumentType.getString(ctx, "reason")))
                    )
                )

                // /pcban add …
                .then(literal("add")
                    // /pcban add nick <value> [reason]
                    .then(literal("nick")
                        .then(argument("value", StringArgumentType.word())
                            .executes(ctx -> banByNick(ctx,
                                    StringArgumentType.getString(ctx, "value"), "Не указана"))
                            .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> banByNick(ctx,
                                        StringArgumentType.getString(ctx, "value"),
                                        StringArgumentType.getString(ctx, "reason")))
                            )
                        )
                    )
                    // /pcban add pc <value> [reason]
                    .then(literal("pc")
                        .then(argument("value", StringArgumentType.word())
                            .executes(ctx -> banByPcName(ctx,
                                    StringArgumentType.getString(ctx, "value"), "Не указана"))
                            .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> banByPcName(ctx,
                                        StringArgumentType.getString(ctx, "value"),
                                        StringArgumentType.getString(ctx, "reason")))
                            )
                        )
                    )
                    // /pcban add hwid <value> [reason]
                    .then(literal("hwid")
                        .then(argument("value", StringArgumentType.word())
                            .executes(ctx -> banByHwid(ctx,
                                    StringArgumentType.getString(ctx, "value"), "Не указана"))
                            .then(argument("reason", StringArgumentType.greedyString())
                                .executes(ctx -> banByHwid(ctx,
                                        StringArgumentType.getString(ctx, "value"),
                                        StringArgumentType.getString(ctx, "reason")))
                            )
                        )
                    )
                )

                // /pcban remove <id>
                .then(literal("remove")
                    .then(argument("id", StringArgumentType.word())
                        .executes(ctx -> removeBan(ctx, StringArgumentType.getString(ctx, "id")))
                    )
                )

                // /pcban list [page]
                .then(literal("list")
                    .executes(ctx -> listBans(ctx, 1))
                    .then(argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> listBans(ctx, IntegerArgumentType.getInteger(ctx, "page")))
                    )
                )

                // /pcban info <player>
                .then(literal("info")
                    .then(argument("player", StringArgumentType.word())
                        .executes(ctx -> showInfo(ctx, StringArgumentType.getString(ctx, "player")))
                    )
                )
        );
    }

    // -------------------------------------------------------------------------
    // /pcban <player> [reason]  — full ban of online player
    // -------------------------------------------------------------------------

    private static int banPlayer(CommandContext<CommandSourceStack> ctx,
                                  String targetName, String reason) {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer target = src.getServer().getPlayerList().getPlayerByName(targetName);

        if (target == null) {
            src.sendFailure(Component.literal("§cИгрок §e" + targetName + "§c не в сети. "
                    + "Используйте /pcban add nick/pc/hwid для оффлайн-бана."));
            return 0;
        }

        String adminName = src.getTextName();
        BanManager mgr = BanManager.getInstance();
        Map<String, String> info = mgr.getPendingInfo(targetName);

        String pcName = "Unknown";
        String hwid   = "Unknown";
        String osInfo = "Unknown";
        String osUser = "Unknown";

        if (info != null) {
            pcName = info.getOrDefault("pc_name",    pcName);
            hwid   = info.getOrDefault("hardware_id", hwid);
            osInfo = info.getOrDefault("os_name",    osInfo)
                     + " " + info.getOrDefault("os_version","");
            osUser = info.getOrDefault("user_name",  osUser);
        }

        PCBanEntry entry = new PCBanEntry(targetName, pcName, hwid, osInfo, osUser,
                adminName, reason, -1L);
        mgr.addBan(entry);

        // Kick the player
        target.connection.disconnect(Component.literal(buildKickMessage(entry)));

        String msg = "§aИгрок §e" + targetName + "§a заблокирован.\n"
                + "§7ID: §f" + entry.getId() + "\n"
                + "§7PC: §f" + pcName + "\n"
                + "§7HWID: §f" + hwid + "\n"
                + "§7Причина: §f" + reason;
        src.sendSuccess(() -> Component.literal(msg), true);
        return 1;
    }

    // -------------------------------------------------------------------------
    // /pcban add nick/pc/hwid
    // -------------------------------------------------------------------------

    private static int banByNick(CommandContext<CommandSourceStack> ctx,
                                  String value, String reason) {
        String admin = ctx.getSource().getTextName();
        PCBanEntry entry = new PCBanEntry(value, null, null, null, null, admin, reason, -1L);
        BanManager.getInstance().addBan(entry);
        ctx.getSource().sendSuccess(() ->
                Component.literal("§aДобавлен бан по нику §e" + value
                        + "§a. ID: §f" + entry.getId()), true);

        // Kick if online right now
        ServerPlayer online = ctx.getSource().getServer().getPlayerList().getPlayerByName(value);
        if (online != null) {
            online.connection.disconnect(Component.literal(buildKickMessage(entry)));
        }
        return 1;
    }

    private static int banByPcName(CommandContext<CommandSourceStack> ctx,
                                    String value, String reason) {
        String admin = ctx.getSource().getTextName();
        PCBanEntry entry = new PCBanEntry(null, value, null, null, null, admin, reason, -1L);
        BanManager.getInstance().addBan(entry);
        ctx.getSource().sendSuccess(() ->
                Component.literal("§aДобавлен бан по имени ПК §e" + value
                        + "§a. ID: §f" + entry.getId()), true);
        return 1;
    }

    private static int banByHwid(CommandContext<CommandSourceStack> ctx,
                                   String value, String reason) {
        String admin = ctx.getSource().getTextName();
        PCBanEntry entry = new PCBanEntry(null, null, value, null, null, admin, reason, -1L);
        BanManager.getInstance().addBan(entry);
        ctx.getSource().sendSuccess(() ->
                Component.literal("§aДобавлен бан по HWID §e" + value
                        + "§a. ID: §f" + entry.getId()), true);
        return 1;
    }

    // -------------------------------------------------------------------------
    // /pcban remove <id>
    // -------------------------------------------------------------------------

    private static int removeBan(CommandContext<CommandSourceStack> ctx, String id) {
        boolean ok = BanManager.getInstance().removeBanById(id);
        if (ok) {
            ctx.getSource().sendSuccess(() ->
                    Component.literal("§aБан §f" + id + "§a удалён."), true);
            return 1;
        } else {
            ctx.getSource().sendFailure(Component.literal("§cБан с ID §f" + id + "§c не найден."));
            return 0;
        }
    }

    // -------------------------------------------------------------------------
    // /pcban list [page]
    // -------------------------------------------------------------------------

    private static int listBans(CommandContext<CommandSourceStack> ctx, int page) {
        List<PCBanEntry> bans = new ArrayList<>(BanManager.getInstance().getActiveBans());
        if (bans.isEmpty()) {
            ctx.getSource().sendSuccess(() ->
                    Component.literal("§7Список банов пуст."), false);
            return 1;
        }

        int total = bans.size();
        int pages = (int) Math.ceil((double) total / PAGE_SIZE);
        int p = Math.max(1, Math.min(page, pages));
        int from = (p - 1) * PAGE_SIZE;
        int to   = Math.min(from + PAGE_SIZE, total);

        StringBuilder sb = new StringBuilder();
        sb.append("§6=== PC-Баны (стр. ").append(p).append("/").append(pages)
          .append(", всего: ").append(total).append(") ===\n");
        for (int i = from; i < to; i++) {
            PCBanEntry e = bans.get(i);
            sb.append("§7[§f").append(e.getId()).append("§7] ");
            if (e.getNickname() != null) sb.append("ник:§e").append(e.getNickname()).append(" §7");
            if (e.getPcName() != null)   sb.append("пк:§a").append(e.getPcName()).append(" §7");
            if (e.getHardwareId() != null) sb.append("hwid:§b").append(e.getHardwareId(), 0, Math.min(8, e.getHardwareId().length())).append("… §7");
            sb.append("| ").append(e.getReason() != null ? e.getReason() : "-").append("\n");
        }

        final String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    // -------------------------------------------------------------------------
    // /pcban info <player>
    // -------------------------------------------------------------------------

    private static int showInfo(CommandContext<CommandSourceStack> ctx, String targetName) {
        BanManager mgr = BanManager.getInstance();
        Map<String, String> info = mgr.getPendingInfo(targetName);

        if (info == null) {
            ctx.getSource().sendFailure(Component.literal(
                    "§cНет сохранённой информации о ПК для §e" + targetName
                    + "§c. Игрок должен быть онлайн и должен был отправить информацию."));
            return 0;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("§6=== Информация о ПК игрока §e").append(targetName).append("§6 ===\n");
        sb.append("§7Имя ПК: §f").append(info.getOrDefault("pc_name", "?")).append("\n");
        sb.append("§7ОС: §f")
          .append(info.getOrDefault("os_name",    "?")).append(" ")
          .append(info.getOrDefault("os_version", "")).append("\n");
        sb.append("§7Архитектура: §f").append(info.getOrDefault("os_arch",  "?")).append("\n");
        sb.append("§7Пользователь ОС: §f").append(info.getOrDefault("user_name", "?")).append("\n");
        sb.append("§7HWID: §f").append(info.getOrDefault("hardware_id", "?")).append("\n");

        final String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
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
