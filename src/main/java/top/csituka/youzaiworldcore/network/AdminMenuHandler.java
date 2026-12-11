package top.csituka.youzaiworldcore.network;

import top.csituka.youzaiworldcore.luckperms.CommandPermissions;

import com.mojang.brigadier.ParseResults;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.mail.MailApiClient;
import top.csituka.youzaiworldcore.mail.MailPermissionHelper;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;
import top.csituka.youzaiworldcore.network.AdminMenuStatePayload.Result;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 在服务端主线程检查管理权限，并以玩家本人的权限调用 Core 模块。 */
final class AdminMenuHandler {
    private AdminMenuHandler() {
    }

    @SuppressWarnings("null")
    static void handle(ServerPlayer player, AdminMenuRequestPayload request) {
        if (!canReply(player)) {
            return;
        }
        var source = player.createCommandSourceStack();
        int allowed = allowedActions(player, source);
        Action action = request.action();
        if ((allowed & action.bit()) == 0) {
            reply(player, request, allowed, Result.DENIED, Optional.empty());
            return;
        }
        if (action == Action.MAIL_SENT) {
            fetchSentMail(player, source, request);
            return;
        }

        switch (action) {
            case WORLD_POOLS, AFK_PLAYERS, LOGIN_COOLDOWN, BACKUPS, RELOAD -> {
                String command = commandFor(action);
                source.getServer().getCommands().performPrefixedCommand(source, command);
            }
            default -> {
            }
        }
        if (canReply(player)) {
            int current = action == Action.RELOAD ? allowedActions(player, player.createCommandSourceStack()) : allowed;
            reply(player, request, current, Result.SUCCESS, Optional.empty());
        }
    }

    @SuppressWarnings("null")
    private static void fetchSentMail(ServerPlayer player, CommandSourceStack source, AdminMenuRequestPayload request) {
        var server = source.getServer();
        CompletableFuture.supplyAsync(MailApiClient::fetchSentList)
                .whenComplete((result, error) -> server.execute(() -> {
                    if (!canReply(player)) {
                        return;
                    }
                    int allowed = allowedActions(player, player.createCommandSourceStack());
                    if ((allowed & Action.MAIL_SENT.bit()) == 0) {
                        reply(player, request, allowed, Result.DENIED, Optional.empty());
                        return;
                    }
                    if (error != null) {
                        DebugLogger.SERVER.exception("AdminMenuHandler", "读取已发送邮件失败", error);
                    }
                    if (result == null || !result.success()) {
                        reply(player, request, allowed, Result.FAILED, Optional.empty());
                    } else {
                        reply(player, request, allowed, Result.SUCCESS,
                                Optional.of(new MailSentListPayload(result.summaries())));
                    }
                }));
    }

    @SuppressWarnings("null")
    private static boolean canReply(ServerPlayer player) {
        return !player.hasDisconnected() && ServerPlayNetworking.canSend(player, AdminMenuStatePayload.ID);
    }

    static boolean mayOpen(ServerPlayer player, CommandSourceStack source) {
        return !AuthPlayerHelper.shouldBlockActions(player)
                && LuckPermsHelper.checkPermission(source, LuckPermsHelper.PERMISSION_ADMIN_MENU,
                        CommandPermissions.LEVEL_OWNERS);
    }

    @SuppressWarnings("null")
    private static int allowedActions(ServerPlayer player, CommandSourceStack source) {
        if (!mayOpen(player, source)) {
            return 0;
        }
        int allowed = Action.STATUS.bit() | Action.OPEN.bit();
        if (MailPermissionHelper.hasMailPermission(player)) {
            allowed |= Action.MAIL_COMPOSE.bit() | Action.MAIL_SENT.bit();
        }
        if (AdminEventHandler.mayConfigure(player, source)) {
            allowed |= Action.EVENTS.bit();
        }
        if (PermissionEditorHandler.mayManage(player) && PermissionEditorHandler.available()
                && ServerPlayNetworking.canSend(player, PermissionEditorStatePayload.ID)) {
            allowed |= Action.PERMISSIONS.bit();
        }
        for (Action action : Action.values()) {
            String command = commandFor(action);
            if (command != null && hasCommand(source, command)) {
                allowed |= action.bit();
            }
        }
        return allowed;
    }

    private static boolean hasCommand(CommandSourceStack source, String command) {
        // 固定命令没有重定向，完整解析即可复用模块当前的 Brigadier 权限和注册条件。
        try {
            return !source.getServer().getCommands().parseBox().parse(command, net.minecraft.commands.ParseContext.of(source)).isEmpty()
                    && source.getServer().getCommands().parseBox().parse(command, net.minecraft.commands.ParseContext.of(source)).unpack() != null;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            return false;
        }
    }

    private static String commandFor(Action action) {
        return switch (action) {
            case WORLD_POOLS -> "yzwc world_pool list";
            case TELEPORT_ANCHORS -> "yzwc teleport_anchor list";
            case AFK_PLAYERS -> "yzwc afk list";
            case LOGIN_COOLDOWN -> "yzwc account mgr login_cooldown";
            case BACKUPS -> "yzwc backup list";
            case RELOAD -> "yzwc reload";
            default -> null;
        };
    }

    @SuppressWarnings("null")
    private static void reply(ServerPlayer player, AdminMenuRequestPayload request, int allowed, Result result,
            Optional<MailSentListPayload> sentMail) {
        int onlinePlayers = allowed == 0 ? 0 : player.level().getServer().getPlayerList().getPlayerCount();
        ServerPlayNetworking.send(player,
                new AdminMenuStatePayload(request.requestId(), allowed, onlinePlayers, result, sentMail));
    }
}
