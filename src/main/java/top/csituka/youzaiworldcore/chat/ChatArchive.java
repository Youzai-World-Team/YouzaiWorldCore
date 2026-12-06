package top.csituka.youzaiworldcore.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.ChatType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import top.csituka.youzaiworldcore.config.ChatArchiveSettings;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.network.ChatLocalRecordPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 服务端生成归档身份和接收范围；一次广播合并为一条，私信不写入公开聊天数据。 */
@SuppressWarnings("null")
public final class ChatArchive {
    private static final String ID_ARG = "archive_message_id";
    private static final Map<String, Draft> DRAFTS = new LinkedHashMap<>();
    private static final IdentityHashMap<Object, String> SYSTEM_IDS = new IdentityHashMap<>();
    private static final Map<UUID, Rate> CLIENT_RATES = new java.util.HashMap<>();
    private static volatile ChatArchiveQueue queue;
    private static volatile MinecraftServer currentServer;
    private ChatArchive() { }

    public static void initialize() {
        ChatArchiveSettings.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            currentServer = server;
            applyConfiguration(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(ChatArchive::finishTick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            finishTick(server); currentServer = null;
            if (queue != null) queue.close(); queue = null; CLIENT_RATES.clear();
        });
    }

    /** 重载后允许开启归档；关闭只暂停采集与上传，保留已持久化的重试记录。 */
    public static void applyConfiguration(MinecraftServer server) {
        if (server != currentServer || queue != null || !ChatArchiveSettings.enabled()) return;
        try { queue = new ChatArchiveQueue(ModPaths.serverData(GlobalSettings.CHAT_ARCHIVE_MODULE).resolve("outbox.db")); }
        catch (Exception error) { DebugLogger.SERVER.exception("ChatArchive", "打开待发送队列", error); }
    }

    private static boolean onServer(ServerPlayer receiver, Runnable task) {
        MinecraftServer server = currentServer;
        if (server == null || server != receiver.level().getServer()) return false;
        if (!server.isSameThread()) {
            server.execute(() -> { if (currentServer == server) task.run(); });
            return false;
        }
        return true;
    }

    public static void ensureMessageId(PlayerChatMessage message) {
        if (queue == null || !ChatArchiveSettings.enabled()) return;
        var extended = (ExtPlayerChatMessage) (Object) message;
        Component id = extended.youzaiworldcore_getArg(ID_ARG);
        if (id == null || id.getString().isEmpty()) {
            UUID value = message.signature() == null ? UUID.randomUUID() : UUID.nameUUIDFromBytes(message.signature().bytes());
            extended.youzaiworldcore_setArg(ID_ARG, Component.literal(value.toString()));
        }
    }

    public static void player(ServerPlayer receiver, PlayerChatMessage message, ChatType.Bound parameters) {
        if (!onServer(receiver, () -> player(receiver, message, parameters))) return;
        if (queue == null || !ChatArchiveSettings.enabled()) return;
        ensureMessageId(message);
        String id = ExtPlayerChatMessage.getArg(message, ID_ARG).getString();
        var info = ChatMessageInfo.fromHeader(parameters.name(), message.decoratedContent());
        record(receiver, id, info, parameters.decorate(message.decoratedContent()), "server", info.kind() == ChatMessageInfo.Kind.PRIVATE);
    }

    public static void system(ServerPlayer receiver, Object source, Component content) {
        if (!onServer(receiver, () -> system(receiver, source, content))) return;
        if (queue == null || !ChatArchiveSettings.enabled()) return;
        String id = SYSTEM_IDS.computeIfAbsent(source, ignored -> UUID.randomUUID().toString());
        // 同一个组件被同一收件人重复发送，属于新的事件，不能当作广播重复副本合并。
        Draft previous = DRAFTS.get(scoped(id));
        if (previous != null && previous.recipients.containsKey(receiver.getUUID())) {
            id = UUID.randomUUID().toString(); SYSTEM_IDS.put(source, id);
        }
        var info = ChatMessageInfo.inspect(content);
        record(receiver, id, info, content, "server", info.kind() == ChatMessageInfo.Kind.PRIVATE);
    }

    public static void local(ServerPlayer player, ChatLocalRecordPayload payload) {
        if (!onServer(player, () -> local(player, payload))) return;
        if (queue == null || !ChatArchiveSettings.enabled()) return;
        var auth = (top.csituka.youzaiworldcore.account.data.PlayerAuthAccess) (Object) player;
        if (!auth.yzwc$canSkipAuth() && !auth.yzwc$isAuthenticated()) return;
        long now = System.currentTimeMillis();
        Rate rate = CLIENT_RATES.get(player.getUUID());
        if (rate == null || now - rate.start > 60_000) rate = new Rate(now, 0);
        if (rate.count >= 120) return;
        CLIENT_RATES.put(player.getUUID(), new Rate(rate.start, rate.count + 1));
        try { UUID.fromString(payload.id()); } catch (IllegalArgumentException error) { return; }
        String id = UUID.nameUUIDFromBytes((player.getUUID() + ":" + payload.id()).getBytes(StandardCharsets.UTF_8)).toString();
        var info = new ChatMessageInfo(ChatMessageInfo.Kind.MOD, player.getName().getString(), Component.literal(payload.content()));
        record(player, id, info, info.body(), "client", true);
    }

    private static String scoped(String id) {
        return UUID.nameUUIDFromBytes((ChatArchiveSettings.serverId() + ":" + id).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static void record(ServerPlayer receiver, String eventId, ChatMessageInfo info, Component content, String origin, boolean privateMessage) {
        String text = content.getString().replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]", "");
        if (text.isBlank()) return;
        if (text.length() > 65_536) text = text.substring(0, 65_536);
        String id = scoped(eventId);
        Draft draft = DRAFTS.get(id);
        if (draft == null) {
            var json = new JsonObject();
            json.addProperty("id", id); json.addProperty("serverId", ChatArchiveSettings.serverId());
            json.addProperty("kind", info.kind().name().toLowerCase(java.util.Locale.ROOT));
            json.addProperty("origin", origin); json.addProperty("visibility", privateMessage ? "private" : "public");
            String sender = info.sender().isBlank() ? "Server" : info.sender();
            json.addProperty("senderName", sender.substring(0, Math.min(sender.length(), 64)));
            var source = receiver.level().getServer().getPlayerList().getPlayerByName(sender);
            json.addProperty("senderUuid", source == null ? "" : source.getUUID().toString());
            json.addProperty("content", text); json.addProperty("occurredAt", System.currentTimeMillis());
            String world = receiver.level().dimension().identifier().toString();
            json.addProperty("world", world.substring(0, Math.min(world.length(), 128)));
            draft = new Draft(json); DRAFTS.put(id, draft);
        }
        draft.recipients.put(receiver.getUUID(), receiver.getName().getString());
    }

    private static void finishTick(MinecraftServer server) {
        if (queue != null && !DRAFTS.isEmpty()) {
            var records = new ArrayList<JsonObject>();
            for (Draft draft : DRAFTS.values()) {
                // 未发送给全部在线玩家的消息属于定向记录，独立权限才能查看。
                String kind = draft.json.get("kind").getAsString();
                if (draft.recipients.size() < server.getPlayerList().getPlayerCount()
                        || draft.recipients.size() == 1 && (kind.equals("game") || kind.equals("mod")))
                    draft.json.addProperty("visibility", "private");
                var recipients = new JsonArray();
                draft.recipients.forEach((id, name) -> { var recipient = new JsonObject();
                    recipient.addProperty("uuid", id.toString()); recipient.addProperty("name", name); recipients.add(recipient); });
                draft.json.add("recipients", recipients); records.add(draft.json);
            }
            queue.enqueue(records);
        }
        DRAFTS.clear(); SYSTEM_IDS.clear();
    }

    private static final class Draft {
        final JsonObject json; final Map<UUID, String> recipients = new LinkedHashMap<>();
        Draft(JsonObject json) { this.json = json; }
    }
    private record Rate(long start, int count) { }
}
