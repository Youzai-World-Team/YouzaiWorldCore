package top.csituka.youzaiworldcore.network;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 管理菜单的权限查询与固定操作请求。 */
@SuppressWarnings("null")
public record AdminMenuRequestPayload(UUID requestId, Action action) implements CustomPacketPayload {
    public static final Type<AdminMenuRequestPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "admin_menu_request"));

    @SuppressWarnings("deprecation")
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminMenuRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.requestId());
                buf.writeEnum(value.action());
            }, buf -> new AdminMenuRequestPayload(buf.readUUID(), buf.readEnum(Action.class)));

    public enum Action {
        STATUS, OPEN, MAIL_COMPOSE, MAIL_SENT, WORLD_POOLS, TELEPORT_ANCHORS, AFK_PLAYERS, LOGIN_COOLDOWN,
        EVENTS, BACKUPS, RELOAD, PERMISSIONS;

        public int bit() {
            return 1 << ordinal();
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
