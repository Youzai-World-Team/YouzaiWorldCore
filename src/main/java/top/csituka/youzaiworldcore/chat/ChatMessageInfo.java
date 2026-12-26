package top.csituka.youzaiworldcore.chat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** 按结构化前缀提取类型和发送者，正文中的伪造标签不改变消息来源。 */
public record ChatMessageInfo(Kind kind, String sender, Component body) {
    public enum Kind { CHAT, PRIVATE, GAME, MOD, ADVANCEMENT, JOIN, DEATH, LEAVE }

    public static ChatMessageInfo inspect(Component message) {
        if (message.getContents().equals(Component.empty().getContents()) && !message.getSiblings().isEmpty())
            return inspect(message.getSiblings().getFirst());
        if (message.getContents() instanceof TranslatableContents text) {
            Object[] args = text.getArgs();
            if (args.length >= 2 && args[0] instanceof Component from && args[1] instanceof Component body) {
                if ("chat.type.text".equals(text.getKey())) return new ChatMessageInfo(Kind.CHAT, from.getString(), body);
                if ("chat.type.announcement".equals(text.getKey()) || "chat.type.emote".equals(text.getKey()))
                    return new ChatMessageInfo(Kind.GAME, from.getString(), body);
                if (ChatMessageStyle.MOD_MESSAGE.equals(text.getKey())) return new ChatMessageInfo(Kind.MOD, from.getString(), body);
                if (ChatMessageStyle.GAME_MESSAGE.equals(text.getKey())) return new ChatMessageInfo(Kind.GAME, from.getString(), body);
                if ("%s >> %s".equals(text.getKey())) return fromHeader(from, body);
            }
        }
        return new ChatMessageInfo(Kind.GAME, "Server", message);
    }

    public static ChatMessageInfo fromHeader(Component header, Component body) {
        header = ChatConversation.unwrap(header);
        if (header.getContents() instanceof TranslatableContents text) {
            String key = text.getKey();
            Object[] args = text.getArgs();
            String sender = args.length >= 4 && args[3] instanceof Component name ? name.getString()
                    : args.length > 0 && args[0] instanceof Component name ? name.getString() : "Server";
            if (ChatMessageStyle.PLAYER_HEADER.equals(key)) return new ChatMessageInfo(Kind.CHAT, sender, body);
            if (ChatMessageStyle.PRIVATE_HEADER.equals(key)) return new ChatMessageInfo(Kind.PRIVATE, sender, body);
            var event = ChatEventType.fromHeaderKey(key);
            if (event != null) return new ChatMessageInfo(Kind.valueOf(event.name()), sender, body);
            return new ChatMessageInfo(Kind.GAME, sender, body);
        }
        return new ChatMessageInfo(Kind.GAME, header.getString(), body);
    }
}
