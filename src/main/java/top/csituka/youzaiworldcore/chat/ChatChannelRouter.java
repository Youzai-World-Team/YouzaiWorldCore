package top.csituka.youzaiworldcore.chat;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import top.csituka.youzaiworldcore.chat.ChatConversation.Channel;
import top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolSettings;
import top.csituka.youzaiworldcore.network.ChatChannelPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 服务端权威频道路由；身份、维度池及主手物品全部取自服务端。 */
@SuppressWarnings("null")
public final class ChatChannelRouter {
    private static final String ITEM = "chat_shared_item";
    private static final Map<UUID, ArrayDeque<Pending>> PENDING = new HashMap<>();
    private record Pending(String text, ChatConversation conversation, Component item, long expires) { }
    private ChatChannelRouter() { }

    public static void receive(ServerPlayer sender, ChatChannelPayload payload) {
        if (sender.hasDisconnected() || payload.text().isBlank() || payload.channel() == Channel.COMMAND) return;
        String dimension = sender.level().dimension().identifier().toString();
        String scope = payload.channel() == Channel.WORLD
                ? DimensionPoolSettings.getPoolByDimension(dimension).map(pool -> pool.id()).orElse("dimension:" + dimension) : dimension;
        var target = sender.level().getServer().getPlayerList().getPlayerByName(payload.target());
        String targetId = target == null ? "" : target.getUUID().toString();
        if (payload.channel() == Channel.PRIVATE && target == null)
            sender.sendSystemMessage(Component.literal("私聊对象当前不在线，消息未发送。"));
        var stack = sender.getMainHandItem().copy();
        Component item = stack.isEmpty() ? Component.literal("[空手]") : Component.empty().append("[")
                .append(stack.getHoverName()).append(" ×" + stack.getCount() + "]")
                .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(stack))));
        var queue = PENDING.computeIfAbsent(sender.getUUID(), ignored -> new ArrayDeque<>());
        queue.removeIf(pending -> pending.expires < System.currentTimeMillis());
        if (queue.size() >= 64) queue.removeFirst();
        queue.addLast(new Pending(payload.text(), new ChatConversation(payload.channel(), scope, sender.getUUID().toString(),
                targetId, target == null ? payload.target() : target.getScoreboardName()), item, System.currentTimeMillis() + 30_000));
    }

    public static void clear(UUID player) { PENDING.remove(player); }
    public static void clear() { PENDING.clear(); }

    /** 广播入口消费一次频道选择；聊天仍经过原版签名、过滤与限流。 */
    public static Component prepare(PlayerChatMessage message, ServerPlayer sender) {
        var queue = PENDING.get(sender.getUUID());
        Pending selected = null;
        if (queue != null) {
            queue.removeIf(pending -> pending.expires < System.currentTimeMillis());
            for (var iterator = queue.iterator(); iterator.hasNext();) {
                var candidate = iterator.next();
                if (candidate.text.equals(message.signedContent())) { selected = candidate; iterator.remove(); break; }
            }
            if (queue.isEmpty()) PENDING.remove(sender.getUUID());
        }
        if (selected == null) return ChatFormatHelper.formatChatHeader(sender);
        ExtPlayerChatMessage.setArg(message, ITEM, selected.item);
        Component header = selected.conversation.channel() == Channel.PRIVATE
                ? ChatFormatHelper.formatPrivateHeader(sender.createCommandSourceStack()) : ChatFormatHelper.formatChatHeader(sender);
        DebugLogger.SERVER.debug("ChatChannel", "聊天频道：玩家={}，频道={}", sender.getScoreboardName(), selected.conversation.channel());
        return ChatConversation.wrap(header, selected.conversation);
    }

    public static boolean accepts(Component header, ServerPlayer receiver) {
        if (ChatConversation.unwrap(header) == header) return true;
        var conversation = ChatConversation.inspect(header);
        String dimension = receiver.level().dimension().identifier().toString();
        String pool = DimensionPoolSettings.getPoolByDimension(dimension).map(value -> value.id()).orElse("dimension:" + dimension);
        return inScope(conversation, receiver.getUUID().toString(), dimension, pool);
    }

    /** 与投递入口共用的范围判断，无客户端或网络状态依赖。 */
    public static boolean inScope(ChatConversation conversation, String receiver, String dimension, String pool) {
        return switch (conversation.channel()) {
            case PRIVATE -> receiver.equals(conversation.senderId()) || receiver.equals(conversation.targetId());
            case DIMENSION -> dimension.equals(conversation.scope());
            case WORLD -> pool.equals(conversation.scope());
            default -> true;
        };
    }

    /** 只替换过滤后的可见占位符，保留正文签名和其他原生样式。 */
    public static PlayerChatMessage item(PlayerChatMessage message) {
        Component item = ExtPlayerChatMessage.getArg(message, ITEM);
        if (item == null || item.getString().isEmpty() || !message.decoratedContent().getString().contains("<item>")) return message;
        return message.withUnsignedContent(expandItem(message.decoratedContent(), item));
    }

    public static Component expandItem(Component body, Component item) {
        var result = Component.empty();
        body.visit((style, text) -> {
            int start = 0, index;
            while ((index = text.indexOf("<item>", start)) >= 0) {
                result.append(Component.literal(text.substring(start, index)).setStyle(style));
                result.append(item.copy().setStyle(item.getStyle().applyTo(style))); start = index + 6;
            }
            result.append(Component.literal(text.substring(start)).setStyle(style)); return java.util.Optional.empty();
        }, body.getStyle());
        return result;
    }
}
