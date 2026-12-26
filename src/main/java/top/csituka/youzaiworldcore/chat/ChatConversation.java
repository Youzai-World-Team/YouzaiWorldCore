package top.csituka.youzaiworldcore.chat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** 服务端写入前缀的频道及私聊双方身份；正文不能伪造频道。 */
public record ChatConversation(Channel channel, String scope, String senderId, String targetId, String targetName) {
    public static final String HEADER = "chat.youzaiworldcore.conversation";

    public enum Channel {
        ALL, WORLD, DIMENSION, COMMAND, PRIVATE
    }

    public static Component wrap(Component header, ChatConversation conversation) {
        return Component.translatableWithFallback(HEADER, "%s", header, conversation.channel.name(),
                conversation.scope, conversation.senderId, conversation.targetId, conversation.targetName);
    }

    public static Component header(Component message) {
        if (message.getContents() instanceof TranslatableContents text && "%s >> %s".equals(text.getKey())
                && text.getArgs().length == 2 && text.getArgs()[0] instanceof Component header)
            return header;
        if (message.getContents().equals(Component.empty().getContents()) && message.getSiblings().size() == 1)
            return header(message.getSiblings().getFirst());
        return message;
    }

    public static Component unwrap(Component header) {
        if (header.getContents() instanceof TranslatableContents text && HEADER.equals(text.getKey())
                && text.getArgs().length == 6 && text.getArgs()[0] instanceof Component original)
            return original;
        return header;
    }

    public static ChatConversation inspect(Component message) {
        Component header = header(message);
        if (header.getContents() instanceof TranslatableContents text && HEADER.equals(text.getKey())
                && text.getArgs().length == 6) {
            Object[] a = text.getArgs();
            try {
                return new ChatConversation(Channel.valueOf(String.valueOf(a[1])), String.valueOf(a[2]),
                        String.valueOf(a[3]), String.valueOf(a[4]), String.valueOf(a[5]));
            } catch (IllegalArgumentException ignored) {
            }
        }
        var info = ChatMessageInfo.inspect(message);
        return new ChatConversation(info.kind() == ChatMessageInfo.Kind.PRIVATE ? Channel.PRIVATE : Channel.ALL, "", "",
                "", "");
    }

    /** 头像上方显示发送时的名称、等级和称号，沿用服务端资料悬停。 */
    @SuppressWarnings("null")
    public static Component identity(Component message) {
        Component header = unwrap(header(message));
        if (header.getContents() instanceof TranslatableContents text) {
            Object[] a = text.getArgs();
            if (a.length == 4 && a[3] instanceof Component _) {
                @SuppressWarnings("null")
                var result = Component.empty().append(name(message));
                boolean metadata = false;
                for (int i : new int[] { 0, 2 })
                    if (a[i] instanceof Component part && !part.getString().isEmpty()) {
                        result.append(metadata ? " · " : "\n");
                        metadata = true;
                        result.append(
                                Component.literal(part.getString()).withStyle(style -> style.withColor(0x929CAA)));
                    }
                return result;
            }
            // /say、/me 的原版绑定只携带名称，等级与称号取发送时已有的资料悬停卡。
            if (a.length == 1 && a[0] instanceof Component from
                    && from.getStyle().getHoverEvent() instanceof net.minecraft.network.chat.HoverEvent.ShowText card) {
                @SuppressWarnings("null")
                var result = Component.empty().append(name(message));
                for (Component line : card.value().getSiblings()) {
                    if (!(line.getContents() instanceof TranslatableContents field) || field.getArgs().length != 1)
                        continue;
                    if ("chat.youzaiworldcore.hover.level".equals(field.getKey()))
                        result.append(Component.literal("\nLv." + field.getArgs()[0])
                                .withStyle(style -> style.withColor(0x929CAA)));
                    if ("chat.youzaiworldcore.hover.title".equals(field.getKey())
                            && field.getArgs()[0] instanceof Component title
                            && !(title.getContents() instanceof TranslatableContents titleText
                                    && "chat.youzaiworldcore.hover.no_title".equals(titleText.getKey())))
                        result.append(Component.literal(" · " + title.getString())
                                .withStyle(style -> style.withColor(0x929CAA)));
                }
                return result;
            }
        }
        return Component.literal(ChatMessageInfo.inspect(message).sender());
    }

    /** 去除行内重复头像与逐字渐变，保留发送时的原生玩家资料悬停。 */
    @SuppressWarnings("null")
    public static Component name(Component message) {
        Component header = unwrap(header(message));
        if (header.getContents() instanceof TranslatableContents text) {
            Object[] a = text.getArgs();
            int index = a.length == 4 ? 3 : 0;
            if (a.length > index && a[index] instanceof Component name)
                return Component.literal(name.getString())
                        .setStyle(name.getStyle().withColor(0xAABFD2).withBold(false));
        }
        return Component.literal(ChatMessageInfo.inspect(message).sender())
                .withStyle(style -> style.withColor(0xAABFD2));
    }

    public static boolean bubble(Component message) {
        var kind = ChatMessageInfo.inspect(message).kind();
        Component header = unwrap(header(message));
        return kind == ChatMessageInfo.Kind.CHAT
                || kind == ChatMessageInfo.Kind.PRIVATE && !ChatMessageStyle.isPrivateReceipt(message)
                || header.getContents() instanceof TranslatableContents text
                        && ChatMessageStyle.GAME_HEADER.equals(text.getKey())
                || message.getContents() instanceof TranslatableContents text
                        && ("chat.type.announcement".equals(text.getKey())
                                || "chat.type.text".equals(text.getKey()) || "chat.type.emote".equals(text.getKey()));
    }
}
