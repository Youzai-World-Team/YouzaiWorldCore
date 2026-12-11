package top.csituka.youzaiworldcore.network;

import top.csituka.youzaiworldcore.luckperms.CommandPermissions;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.luckperms.LuckPermsPermissionEditor;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload.Action;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Result;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 在服务端核验权限，并串行处理同一玩家的权限数据请求。 */
final class PermissionEditorHandler {
    // 仅在服务端主线程使用。连接对象避免旧连接的回调影响重连后的请求。
    private static final Set<ServerPlayer> REQUESTS = new HashSet<>();
    private static final Set<UUID> TARGETS = new HashSet<>();

    private PermissionEditorHandler() {
    }

    static boolean mayManage(ServerPlayer player) {
        // 此工具可以授予任意 LuckPerms 节点，沿用原版服主权限作为管理边界。
        if (player.hasDisconnected() || AuthPlayerHelper.shouldBlockActions(player))
            return false;
        var server = player.level().getServer();
        return CommandPermissions.LEVEL_OWNERS.check(server.getProfilePermissions(new NameAndId(player.getGameProfile())));
    }

    static boolean available() {
        return LuckPermsHelper.isLuckPermsLoaded() && LuckPermsPermissionEditor.available();
    }

    @SuppressWarnings("null")
    static void handle(ServerPlayer player, PermissionEditorRequestPayload request) {
        if (!canReply(player))
            return;
        if (!mayManage(player)) {
            reply(player, request, Result.DENIED);
            return;
        }
        if (!available()) {
            reply(player, request, Result.UNAVAILABLE);
            return;
        }

        UUID target = request.target().orElse(null);
        boolean find = request.action() == Action.FIND;
        if (find == (target != null) || request.offset() < 0
                || request.limit() < 1 || request.limit() > PermissionEditorRequestPayload.MAX_ROWS) {
            reply(player, request, Result.INVALID);
            return;
        }
        if (REQUESTS.contains(player) || (target != null && !TARGETS.add(target))) {
            reply(player, request, Result.BUSY);
            return;
        }
        REQUESTS.add(player);

        var server = player.level().getServer();
        CompletableFuture<PermissionEditorStatePayload> response;
        try {
            response = LuckPermsPermissionEditor.execute(player, request, () -> mayManage(player));
        } catch (RuntimeException error) {
            response = CompletableFuture.failedFuture(error);
        }
        response.whenComplete((state, error) -> server.execute(() -> {
            REQUESTS.remove(player);
            if (target != null)
                TARGETS.remove(target);
            if (error != null) {
                DebugLogger.SERVER.exception("PermissionEditor", "处理权限管理请求失败", error);
            }
            if (!canReply(player))
                return;
            if (!mayManage(player)) {
                reply(player, request, Result.DENIED);
            } else if (error != null) {
                reply(player, request, Result.FAILED);
            } else {
                ServerPlayNetworking.send(player, state);
            }
        }));
    }

    @SuppressWarnings("null")
    private static boolean canReply(ServerPlayer player) {
        return !player.hasDisconnected() && ServerPlayNetworking.canSend(player, PermissionEditorStatePayload.ID);
    }

    @SuppressWarnings("null")
    private static void reply(ServerPlayer player, PermissionEditorRequestPayload request, Result result) {
        ServerPlayNetworking.send(player, PermissionEditorStatePayload.of(request.requestId(), result));
    }
}
