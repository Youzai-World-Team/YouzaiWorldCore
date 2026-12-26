package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 双向聊天保护能力握手；随机令牌只在本次连接有效，不是账户身份认证。 */
@SuppressWarnings("null")
public record ChatPrivacyPayload(int protocol, long token, boolean protectedChat) implements CustomPacketPayload {
    public static final int PROTOCOL = 1;
    public static final Type<ChatPrivacyPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "chat_privacy_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChatPrivacyPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.protocol());
                buffer.writeLong(payload.token());
                buffer.writeBoolean(payload.protectedChat());
            }, buffer -> new ChatPrivacyPayload(buffer.readVarInt(), buffer.readLong(), buffer.readBoolean()));

    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
}
