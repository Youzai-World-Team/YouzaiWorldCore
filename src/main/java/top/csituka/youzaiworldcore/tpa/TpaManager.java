package top.csituka.youzaiworldcore.tpa;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.network.TpaRequestPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 玩家之间的传送请求（/tpa）。
 * <p>
 * 请求只保存在内存：被请求玩家收到 {@link TpaRequestPayload} 后在界面顶部弹出确认条，
 * 按 Y / N 回包，过期时间在响应时校验，因此不需要额外的心跳或清理任务。
 * </p>
 */
@SuppressWarnings("null")
public final class TpaManager {

    private static final DebugLogger.ModuleLogger LOG = DebugLogger.SERVER.module("TpaManager");

    private static final long REQUEST_TTL_MILLIS = 60_000L;
    private static final long COOLDOWN_MILLIS = 5_000L;

    private record Pending(UUID requesterId, String requesterName, long createdAt) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private TpaManager() {
    }

    public enum RequestResult {
        SENT, COOLDOWN
    }

    public enum ResponseResult {
        ACCEPTED, DENIED, NONE, EXPIRED, REQUESTER_OFFLINE
    }

    /** 记录请求并把确认条推给目标玩家；旧请求会被新请求替换并通知原发起者。 */
    public static RequestResult request(ServerPlayer requester, ServerPlayer target) {
        long now = System.currentTimeMillis();
        Long last = COOLDOWN.get(requester.getUUID());
        if (last != null && now - last < COOLDOWN_MILLIS)
            return RequestResult.COOLDOWN;
        COOLDOWN.put(requester.getUUID(), now);

        Pending previous = PENDING.put(target.getUUID(),
                new Pending(requester.getUUID(), requester.getName().getString(), now));
        if (previous != null) {
            ServerPlayer old = target.level().getServer().getPlayerList().getPlayer(previous.requesterId());
            if (old != null)
                old.sendSystemMessage(Component.translatable(
                        "youzaiworldcore.message.command.tpa.superseded",
                        requester.getDisplayName()));
        }

        ServerPlayNetworking.send(target, new TpaRequestPayload(requester.getName().getString()));
        LOG.debug("{} 向 {} 发送传送请求", requester.getName().getString(), target.getName().getString());
        return RequestResult.SENT;
    }

    /** 处理确认条回包：同意时把发起者传送到目标玩家身边。 */
    public static ResponseResult respond(ServerPlayer target, boolean accept) {
        Pending pending = PENDING.remove(target.getUUID());
        if (pending == null)
            return ResponseResult.NONE;
        if (System.currentTimeMillis() - pending.createdAt() > REQUEST_TTL_MILLIS)
            return ResponseResult.EXPIRED;

        ServerPlayer requester = target.level().getServer().getPlayerList().getPlayer(pending.requesterId());
        if (requester == null) {
            target.sendSystemMessage(Component.translatable(
                    "youzaiworldcore.message.command.tpa.requester_offline",
                    pending.requesterName()));
            return ResponseResult.REQUESTER_OFFLINE;
        }

        // 允许对自己发起请求，此时只回一条结果，避免同一玩家收到两条镜像消息。
        boolean self = requester.getUUID().equals(target.getUUID());

        if (accept) {
            requester.teleportTo(target.level(), target.getX(), target.getY(), target.getZ(), Set.of(),
                    target.getYRot(), target.getXRot(), true);
            target.sendSystemMessage(Component.translatable(
                    "youzaiworldcore.message.command.tpa.accepted", requester.getDisplayName()));
            if (!self)
                requester.sendSystemMessage(Component.translatable(
                        "youzaiworldcore.message.command.tpa.accepted_notify", target.getDisplayName()));
            LOG.debug("{} 同意 {} 的传送请求", target.getName().getString(), pending.requesterName());
            return ResponseResult.ACCEPTED;
        }

        target.sendSystemMessage(Component.translatable(
                "youzaiworldcore.message.command.tpa.denied", requester.getDisplayName()));
        if (!self)
            requester.sendSystemMessage(Component.translatable(
                    "youzaiworldcore.message.command.tpa.denied_notify", target.getDisplayName()));
        return ResponseResult.DENIED;
    }

    /** 玩家下线时清掉与他相关的请求与冷却，避免残留。 */
    public static void clear(UUID playerId) {
        PENDING.remove(playerId);
        PENDING.values().removeIf(pending -> pending.requesterId().equals(playerId));
        COOLDOWN.remove(playerId);
    }
}
