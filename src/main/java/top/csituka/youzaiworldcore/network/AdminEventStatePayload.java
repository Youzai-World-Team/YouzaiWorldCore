package top.csituka.youzaiworldcore.network;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.event.ManagedEvent;

/** 服务端确认的全局事件配置和本次操作结果。 */
@SuppressWarnings("null")
public record AdminEventStatePayload(UUID requestId, Result result, int enabledEvents, double chance,
        int cooldownSeconds) implements CustomPacketPayload {
    public static final Type<AdminEventStatePayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "admin_event_state"));

    @SuppressWarnings("deprecation")
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminEventStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUUID(value.requestId());
                buf.writeEnum(value.result());
                buf.writeVarInt(value.enabledEvents());
                buf.writeDouble(value.chance());
                buf.writeVarInt(value.cooldownSeconds());
            }, buf -> new AdminEventStatePayload(buf.readUUID(), buf.readEnum(Result.class), buf.readVarInt(),
                    buf.readDouble(), buf.readVarInt()));

    public enum Result { SUCCESS, DENIED, INVALID, FAILED }

    public boolean enabled(ManagedEvent event) {
        return (enabledEvents & event.bit()) != 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
