package top.csituka.youzaiworldcore.client.chat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.ChatPrivacyClientSettings;
import top.csituka.youzaiworldcore.client.config.TelemetryClientSettings;
import top.csituka.youzaiworldcore.network.ChatPrivacyPayload;

/** 本机强制无签名聊天及服务端能力检查，不保存允许签名的服务器例外。 */
@SuppressWarnings("null")
public final class ChatPrivacyClient {
    private static ClientPacketListener owner;
    private static boolean verified;
    private static int ticksLeft;

    private ChatPrivacyClient() { }

    public static void initialize() {
        ChatPrivacyClientSettings.load();
        TelemetryClientSettings.load();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (owner != handler) { owner = handler; verified = false; }
            ticksLeft = 200;
            if (ChatPrivacyClientSettings.requireServer() && !ClientPlayNetworking.canSend(ChatPrivacyPayload.ID)) reject(handler);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (owner == handler) { owner = null; verified = false; ticksLeft = 0; }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (owner != null && client.getConnection() == owner && !verified
                    && ChatPrivacyClientSettings.requireServer() && ticksLeft > 0 && --ticksLeft == 0) reject(owner);
        });
    }

    /** 同步服务器的实际保护开关，并回送当前连接令牌和客户端保护能力。 */
    public static void receive(Minecraft client, ClientPacketListener connection, ChatPrivacyPayload payload) {
        if (client.getConnection() != connection) return;
        owner = connection;
        verified = payload.protocol() == ChatPrivacyPayload.PROTOCOL && payload.protectedChat();
        if (ChatPrivacyClientSettings.requireServer() && !verified) { reject(connection); return; }
        if (ClientPlayNetworking.canSend(ChatPrivacyPayload.ID)) {
            ClientPlayNetworking.send(new ChatPrivacyPayload(ChatPrivacyPayload.PROTOCOL, payload.token(), ChatPrivacyClientSettings.enabled()));
        }
    }

    private static void reject(ClientPacketListener connection) {
        ticksLeft = 0;
        connection.getConnection().disconnect(Component.translatable("disconnect.youzaiworldcore.chat_privacy.server_required"));
    }
}
