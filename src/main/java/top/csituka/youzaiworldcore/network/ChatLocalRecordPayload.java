package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S：客户端本机产生的聊天通知，由服务端绑定真实报告者身份。 */
public record ChatLocalRecordPayload(String id, String content) implements CustomPacketPayload {
    public static final Type<ChatLocalRecordPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "chat_local_record"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChatLocalRecordPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ChatLocalRecordPayload decode(RegistryFriendlyByteBuf buf) {
            return new ChatLocalRecordPayload(buf.readUtf(36), buf.readUtf(8192));
        }

        @SuppressWarnings("null")
        @Override
        public void encode(RegistryFriendlyByteBuf buf, ChatLocalRecordPayload value) {
            buf.writeUtf(value.id(), 36);
            buf.writeUtf(value.content(), 8192);
        }
    };

    @SuppressWarnings("null")
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
