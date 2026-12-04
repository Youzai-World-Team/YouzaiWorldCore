package top.csituka.youzaiworldcore.network;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 权限管理页对单个玩家的查询或修改请求。 */
@SuppressWarnings({"null", "deprecation"})
public record PermissionEditorRequestPayload(UUID requestId, Action action, Optional<UUID> target,
        String input, int offset, int limit, Optional<UUID> entry, boolean allowed, Expiry expiry)
        implements CustomPacketPayload {
    public static final int MAX_INPUT = 256;
    public static final int MAX_ROWS = 12;
    public static final Type<PermissionEditorRequestPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "permission_editor_request"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<UUID>> UUID_CODEC =
            ByteBufCodecs.optional(net.minecraft.core.UUIDUtil.STREAM_CODEC.cast());

    public static final StreamCodec<RegistryFriendlyByteBuf, PermissionEditorRequestPayload> STREAM_CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeUUID(value.requestId());
                buf.writeEnum(value.action());
                UUID_CODEC.encode(buf, value.target());
                buf.writeUtf(value.input(), MAX_INPUT);
                buf.writeVarInt(value.offset());
                buf.writeVarInt(value.limit());
                UUID_CODEC.encode(buf, value.entry());
                buf.writeBoolean(value.allowed());
                buf.writeEnum(value.expiry());
            }, buf -> new PermissionEditorRequestPayload(buf.readUUID(), buf.readEnum(Action.class),
                    UUID_CODEC.decode(buf), buf.readUtf(MAX_INPUT), buf.readVarInt(), buf.readVarInt(),
                    UUID_CODEC.decode(buf), buf.readBoolean(), buf.readEnum(Expiry.class)));

    public enum Action {
        FIND, LIST, CHECK, ADD, EDIT, REMOVE;

        public boolean writes() {
            return this == ADD || this == EDIT || this == REMOVE;
        }
    }

    public enum Expiry {
        KEEP(0), PERMANENT(0), HOUR(3600), DAY(86400), WEEK(604800), MONTH(2592000);

        private final long seconds;

        Expiry(long seconds) {
            this.seconds = seconds;
        }

        public long seconds() {
            return seconds;
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
