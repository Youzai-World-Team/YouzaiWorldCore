package top.csituka.youzaiworldcore.network;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 管理菜单的当前权限、在线人数与请求结果。 */
@SuppressWarnings("null")
public record AdminMenuStatePayload(UUID requestId, int actions, int onlinePlayers, Result result,
        Optional<MailSentListPayload> sentMail)
        implements CustomPacketPayload {
    public static final Type<AdminMenuStatePayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "admin_menu_state"));

    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<MailSentListPayload>> SENT_MAIL_CODEC =
            ByteBufCodecs.optional(MailSentListPayload.STREAM_CODEC);

    @SuppressWarnings("deprecation")
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminMenuStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.requestId());
                buf.writeVarInt(value.actions());
                buf.writeVarInt(value.onlinePlayers());
                buf.writeEnum(value.result());
                SENT_MAIL_CODEC.encode(buf, value.sentMail());
            }, buf -> new AdminMenuStatePayload(buf.readUUID(), buf.readVarInt(), buf.readVarInt(),
                    buf.readEnum(Result.class), SENT_MAIL_CODEC.decode(buf)));

    public enum Result { SUCCESS, DENIED, FAILED }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
