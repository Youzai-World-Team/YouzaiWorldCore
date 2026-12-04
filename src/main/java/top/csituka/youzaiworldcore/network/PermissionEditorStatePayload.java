package top.csituka.youzaiworldcore.network;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 单次权限管理响应。列表分批返回，条目 ID 用于识别编辑期间的并发更改。 */
@SuppressWarnings({"null", "deprecation"})
public record PermissionEditorStatePayload(UUID requestId, Result result, Optional<Target> target,
        int offset, int total, List<Entry> entries) implements CustomPacketPayload {
    public static final Type<PermissionEditorStatePayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "permission_editor_state"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Target>> TARGET_CODEC =
            ByteBufCodecs.optional(StreamCodec.of((buf, value) -> {
                buf.writeUUID(value.id());
                buf.writeUtf(value.name(), 64);
                buf.writeBoolean(value.online());
            }, buf -> new Target(buf.readUUID(), buf.readUtf(64), buf.readBoolean())));
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Entry>> ENTRIES_CODEC =
            StreamCodec.<RegistryFriendlyByteBuf, Entry>of((buf, value) -> {
                buf.writeUUID(value.id());
                buf.writeUtf(value.node(), 512);
                buf.writeBoolean(value.allowed());
                buf.writeLong(value.expiry());
                buf.writeUtf(value.contexts(), 512);
            }, buf -> new Entry(buf.readUUID(), buf.readUtf(512), buf.readBoolean(), buf.readLong(), buf.readUtf(512)))
                    .apply(ByteBufCodecs.list(PermissionEditorRequestPayload.MAX_ROWS));

    public static final StreamCodec<RegistryFriendlyByteBuf, PermissionEditorStatePayload> STREAM_CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeUUID(value.requestId());
                buf.writeEnum(value.result());
                TARGET_CODEC.encode(buf, value.target());
                buf.writeVarInt(value.offset());
                buf.writeVarInt(value.total());
                ENTRIES_CODEC.encode(buf, value.entries());
            }, buf -> new PermissionEditorStatePayload(buf.readUUID(), buf.readEnum(Result.class),
                    TARGET_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt(), ENTRIES_CODEC.decode(buf)));

    public enum Result {
        OK, SAVED, REMOVED, ALLOWED, BLOCKED, UNSET, NOT_FOUND, INVALID, EXISTS, STALE, DENIED, UNAVAILABLE, BUSY, FAILED
    }

    public record Target(UUID id, String name, boolean online) {
    }

    /** expiry 为 Unix 秒，0 表示永久。空 contexts 表示全局。 */
    public record Entry(UUID id, String node, boolean allowed, long expiry, String contexts) {
    }

    public static PermissionEditorStatePayload of(UUID id, Result result) {
        return new PermissionEditorStatePayload(id, result, Optional.empty(), 0, 0, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
