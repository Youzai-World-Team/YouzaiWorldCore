package top.csituka.youzaiworldcore.chat.privacy;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.config.ChatPrivacySettings;
import top.csituka.youzaiworldcore.network.ChatPrivacyPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 服务端按真实连接检查客户端保护能力；配置位于 chat_privacy_module。 */
@SuppressWarnings("null")
public final class ChatPrivacyServer {
    private record Pending(long token, long deadline) { }
    private static final Map<ServerPlayer, Pending> PENDING = new HashMap<>();
    private static long ticks;

    private ChatPrivacyServer() { }

    public static void initialize() {
        ChatPrivacySettings.load();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> challenge(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PENDING.remove(handler.getPlayer()));
        ServerTickEvents.END_SERVER_TICK.register(ChatPrivacyServer::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { PENDING.clear(); ticks = 0; });
    }

    private static void challenge(ServerPlayer player) {
        PENDING.remove(player);
        if (!ServerPlayNetworking.canSend(player, ChatPrivacyPayload.ID)) {
            if (ChatPrivacySettings.requireClient()) reject(player, "client_required");
            return;
        }
        long token = ThreadLocalRandom.current().nextLong();
        PENDING.put(player, new Pending(token, ticks + ChatPrivacySettings.handshakeTimeoutTicks()));
        ServerPlayNetworking.send(player, new ChatPrivacyPayload(ChatPrivacyPayload.PROTOCOL, token, ChatPrivacySettings.enabled()));
    }

    /** 仅接受对应玩家当前挑战的回复；未要求对端时不因保护关闭而踢出。 */
    public static void receive(ServerPlayer player, ChatPrivacyPayload payload) {
        if (player.hasDisconnected()) return;
        Pending pending = PENDING.get(player);
        if (pending == null || payload.token() != pending.token()) return;
        PENDING.remove(player);
        if (ChatPrivacySettings.requireClient()
                && (payload.protocol() != ChatPrivacyPayload.PROTOCOL || !payload.protectedChat())) {
            reject(player, "client_required");
        } else {
            DebugLogger.SERVER.debug("ChatPrivacy", "客户端保护握手：玩家={}，保护={}", player.getScoreboardName(), payload.protectedChat());
        }
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        var iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (entry.getKey().hasDisconnected()) { iterator.remove(); continue; }
            if (ticks >= entry.getValue().deadline()) {
                iterator.remove();
                if (ChatPrivacySettings.requireClient()) reject(entry.getKey(), "handshake_timeout");
            }
        }
    }

    /** 重载时重新握手；聊天解码策略的变更在重连后应用。 */
    public static void reload(MinecraftServer server) {
        boolean wasEnabled = ChatPrivacySettings.enabled();
        ChatPrivacySettings.load();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (wasEnabled != ChatPrivacySettings.enabled()) reject(player, "settings_changed");
            else challenge(player);
        }
    }

    private static void reject(ServerPlayer player, String key) {
        DebugLogger.SERVER.notice("ChatPrivacy", "拒绝未满足聊天保护要求的连接：{}，{}", player.getScoreboardName(), key);
        player.connection.disconnect(Component.translatable("disconnect.youzaiworldcore.chat_privacy." + key));
    }
}
