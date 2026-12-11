package top.csituka.youzaiworldcore.command;

import top.csituka.youzaiworldcore.luckperms.CommandPermissions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.afk.AfkManager;
import top.csituka.youzaiworldcore.afk.AfkActivityState.DetectMode;
import top.csituka.youzaiworldcore.config.AfkConfig;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Locale;

/**
 * AFK 管理命令：{@code /yzwc afk ...}
 * <p>
 * 子命令：
 * <ul>
 * <li>{@code afk} — 手动切换本人 AFK 状态（需
 * {@code youzaiworldcore.command.function.afk}，默认所有人可用）</li>
 * <li>{@code afk status [player]} — 查询本人（或指定玩家，需管理权限）AFK 状态</li>
 * <li>{@code afk list} — 列出所有 AFK 玩家（需管理权限）</li>
 * <li>{@code afk settings <key> <value>} — 运行时修改 AFK 配置（需管理权限）</li>
 * </ul>
 * 管理权限节点：{@code youzaiworldcore.command.admin.afk}，LP 缺失时回退 OP 4。
 * </p>
 */
@SuppressWarnings("null")
public class AfkCommand {

    private static final String MODULE = "AfkCommand";

    private AfkCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        DebugLogger.SERVER.entering(MODULE, "register");

        dispatcher.register(Commands.literal("yzwc")
                .then(Commands.literal("afk")
                        .requires(src -> LuckPermsHelper.checkPermission(
                                src, LuckPermsHelper.PERMISSION_AFK_USE, CommandPermissions.LEVEL_ALL))
                        .executes(AfkCommand::toggle)
                        .then(Commands.literal("status")
                                .executes(AfkCommand::querySelf)
                                .then(Commands.argument("player", EntityArgument.player())
                                        .requires(src -> LuckPermsHelper.checkPermission(
                                                src, LuckPermsHelper.PERMISSION_AFK_ADMIN,
                                                CommandPermissions.LEVEL_ADMINS))
                                        .executes(AfkCommand::queryOther)))
                        .then(Commands.literal("list")
                                .requires(src -> LuckPermsHelper.checkPermission(
                                        src, LuckPermsHelper.PERMISSION_AFK_ADMIN,
                                        CommandPermissions.LEVEL_ADMINS))
                                .executes(AfkCommand::list))
                        // /yzwc afk settings <key> <value>
                        .then(Commands.literal("settings")
                                .requires(src -> LuckPermsHelper.checkPermission(
                                        src, LuckPermsHelper.PERMISSION_AFK_ADMIN,
                                        CommandPermissions.LEVEL_ADMINS))
                                .then(Commands.argument("key", StringArgumentType.word())
                                        .then(Commands.argument("value", StringArgumentType.greedyString())
                                                .executes(AfkCommand::setSetting))))));

        DebugLogger.SERVER.exiting(MODULE, "register");
    }

    // ==================== 手动切换 ====================

    private static int toggle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "toggle");
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        if (!AfkConfig.isEnabled() || !AfkConfig.isManualToggleEnabled()) {
            player.sendSystemMessage(Component.translatable(
                    "youzaiworldcore.message.afk.command.manual_disabled"));
            DebugLogger.SERVER.exiting(MODULE, "toggle", "manual-disabled");
            return 0;
        }
        boolean nowAfk = AfkManager.toggleManual(player);
        player.sendSystemMessage(Component.translatable(nowAfk
                ? "youzaiworldcore.message.afk.command.toggle_entered"
                : "youzaiworldcore.message.afk.command.toggle_left"));
        DebugLogger.SERVER.info(MODULE, "{} 手动切换 AFK → {}", player.getName().getString(), nowAfk);
        DebugLogger.SERVER.exiting(MODULE, "toggle", "nowAfk=" + nowAfk);
        return 1;
    }

    // ==================== 查询 ====================

    private static int querySelf(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "querySelf");
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        boolean afk = AfkManager.isAfk(player);
        player.sendSystemMessage(Component.translatable(afk
                ? "youzaiworldcore.message.afk.command.status_self_afk"
                : "youzaiworldcore.message.afk.command.status_self_active"));
        DebugLogger.SERVER.exiting(MODULE, "querySelf", "afk=" + afk);
        return 1;
    }

    private static int queryOther(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "queryOther");
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        boolean afk = AfkManager.isAfk(target);
        ctx.getSource().sendSuccess(() -> Component.translatable(afk
                        ? "youzaiworldcore.message.afk.command.status_other_afk"
                        : "youzaiworldcore.message.afk.command.status_other_active",
                target.getName()), false);
        DebugLogger.SERVER.exiting(MODULE, "queryOther", "target=" + target.getName().getString() + ", afk=" + afk);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        DebugLogger.SERVER.entering(MODULE, "list");
        var afkUuids = AfkManager.getAfkPlayers();
        var server = ctx.getSource().getServer();
        var afkPlayers = new java.util.ArrayList<ServerPlayer>();
        for (var uuid : afkUuids) {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p != null) {
                afkPlayers.add(p);
            }
        }
        if (afkPlayers.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable(
                    "youzaiworldcore.message.afk.command.list_empty"), false);
        } else {
            ctx.getSource().sendSuccess(() -> Component.translatable(
                    "youzaiworldcore.message.afk.command.list_header", afkPlayers.size()), false);
            for (ServerPlayer p : afkPlayers) {
                ServerPlayer fixed = p;
                ctx.getSource().sendSuccess(() -> Component.translatable(
                        "youzaiworldcore.message.afk.command.list_entry", fixed.getName()), false);
            }
        }
        DebugLogger.SERVER.debug(MODULE, "{} 查询 AFK 列表，共 {} 人", ctx.getSource().getTextName(), afkPlayers.size());
        DebugLogger.SERVER.exiting(MODULE, "list");
        return 1;
    }

    // ==================== 配置修改 ====================

    private static int setSetting(CommandContext<CommandSourceStack> ctx) {
        DebugLogger.SERVER.entering(MODULE, "setSetting");
        String key = StringArgumentType.getString(ctx, "key");
        String value = StringArgumentType.getString(ctx, "value");
        DebugLogger.SERVER.info(MODULE, "修改 AFK 配置: {} = {}（执行者 {}）", key, value, ctx.getSource().getTextName());

        try {
            switch (key) {
                case "enabled" -> {
                    boolean v = parseBool(value);
                    boolean changed = AfkConfig.isEnabled() != v;
                    AfkConfig.setEnabled(v);
                    AfkManager.applyConfiguration(ctx.getSource().getServer(), changed);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                case "detect_mode" -> {
                    DetectMode mode = DetectMode.valueOf(value.toUpperCase(Locale.ROOT));
                    boolean changed = AfkConfig.getDetectMode() != mode;
                    AfkConfig.setDetectMode(mode);
                    AfkManager.applyConfiguration(ctx.getSource().getServer(), changed);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, mode), true);
                }
                case "threshold", "threshold_seconds" -> {
                    int seconds = Integer.parseInt(value);
                    if (seconds < AfkConfig.MIN_THRESHOLD_SECONDS) {
                        throw new IllegalArgumentException("threshold must be >= "
                                + AfkConfig.MIN_THRESHOLD_SECONDS);
                    }
                    AfkConfig.setThresholdSeconds(seconds);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, seconds), true);
                }
                case "tab_prefix", "tab_prefix_enabled" -> {
                    boolean v = parseBool(value);
                    AfkConfig.setTabPrefixEnabled(v);
                    AfkManager.refreshAllTabDisplays(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                case "nametag_prefix", "nametag_prefix_enabled" -> {
                    boolean v = parseBool(value);
                    AfkConfig.setNametagPrefixEnabled(v);
                    AfkManager.applyConfiguration(ctx.getSource().getServer(), false);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                case "prefix" -> {
                    AfkConfig.setPrefix(value);
                    AfkManager.applyConfiguration(ctx.getSource().getServer(), false);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, value), true);
                }
                case "broadcast", "broadcast_enabled" -> {
                    boolean v = parseBool(value);
                    AfkConfig.setBroadcastEnabled(v);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                case "invulnerable", "invulnerable_enabled" -> {
                    boolean v = parseBool(value);
                    AfkConfig.setInvulnerableEnabled(v);
                    // 伤害入口直接读取当前配置，无需修改药水效果。
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                case "auto_kick", "auto_kick_seconds" -> {
                    int seconds = Integer.parseInt(value);
                    if (seconds < 0 || (seconds > 0 && seconds < AfkConfig.getThresholdSeconds())) {
                        throw new IllegalArgumentException("auto_kick must be 0 or >= threshold");
                    }
                    AfkConfig.setAutoKickSeconds(seconds);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, seconds), true);
                }
                case "manual_toggle", "manual_toggle_enabled" -> {
                    boolean v = parseBool(value);
                    AfkConfig.setManualToggleEnabled(v);
                    ctx.getSource().sendSuccess(() -> Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_updated", key, v), true);
                }
                default -> {
                    ctx.getSource().sendFailure(Component.translatable(
                            "youzaiworldcore.message.afk.command.settings_unknown_key", key));
                    DebugLogger.SERVER.exiting(MODULE, "setSetting", "unknown-key");
                    return 0;
                }
            }
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendFailure(Component.translatable(
                    "youzaiworldcore.message.afk.command.settings_invalid_value", key, value));
            DebugLogger.SERVER.warn(MODULE, "配置值非法: key={}, value={}", key, value);
            DebugLogger.SERVER.exiting(MODULE, "setSetting", "invalid-value");
            return 0;
        }

        DebugLogger.SERVER.exiting(MODULE, "setSetting", "1");
        return 1;
    }

    private static boolean parseBool(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> throw new IllegalArgumentException("invalid boolean: " + value);
        };
    }
}
