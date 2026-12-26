package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.chat.ChatConversation.Channel;

/** C2S：下一条原版签名消息的频道，按正文匹配，避免异步过滤串台。 */
@SuppressWarnings("null")
public record ChatChannelPayload(Channel channel, String target, String text) implements CustomPacketPayload {
    public static final Type<ChatChannelPayload> ID = new Type<>(Identifier.fromNamespaceAndPath("youzaiworldcore", "chat_channel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChatChannelPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override public ChatChannelPayload decode(RegistryFriendlyByteBuf buf) {
            int ordinal = buf.readVarInt();
            if (ordinal < 0 || ordinal >= Channel.values().length) throw new IllegalArgumentException("无效聊天频道");
            return new ChatChannelPayload(Channel.values()[ordinal], buf.readUtf(16), buf.readUtf(256));
        }
        @Override public void encode(RegistryFriendlyByteBuf buf, ChatChannelPayload value) {
            buf.writeVarInt(value.channel.ordinal()); buf.writeUtf(value.target, 16); buf.writeUtf(value.text, 256);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
