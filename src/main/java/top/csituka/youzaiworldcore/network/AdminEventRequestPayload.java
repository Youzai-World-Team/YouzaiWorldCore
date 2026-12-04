package top.csituka.youzaiworldcore.network;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.event.ManagedEvent;

/** 查询事件设置，或设置单个开关、生成概率及冷却秒数。 */
@SuppressWarnings("null")
public record AdminEventRequestPayload(UUID requestId, Change change) implements CustomPacketPayload {
    public static final Type<AdminEventRequestPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "admin_event_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AdminEventRequestPayload> STREAM_CODEC = StreamCodec
            .of(AdminEventRequestPayload::encode, AdminEventRequestPayload::decode);

    private enum Kind {
        QUERY, TOGGLE, CHANCE, COOLDOWN
    }

    public sealed interface Change permits Query, Toggle, SetChance, SetCooldown {
    }

    public record Query() implements Change {
    }

    public record Toggle(ManagedEvent event, boolean enabled) implements Change {
    }

    public record SetChance(double chance) implements Change {
    }

    public record SetCooldown(int seconds) implements Change {
    }

    @SuppressWarnings("deprecation")
    private static void encode(RegistryFriendlyByteBuf buf, AdminEventRequestPayload payload) {
        buf.writeUUID(payload.requestId());
        switch (payload.change()) {
            case Query _ -> buf.writeEnum(Kind.QUERY);
            case Toggle toggle -> {
                buf.writeEnum(Kind.TOGGLE);
                buf.writeEnum(toggle.event());
                buf.writeBoolean(toggle.enabled());
            }
            case SetChance chance -> {
                buf.writeEnum(Kind.CHANCE);
                buf.writeDouble(chance.chance());
            }
            case SetCooldown cooldown -> {
                buf.writeEnum(Kind.COOLDOWN);
                buf.writeVarInt(cooldown.seconds());
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static AdminEventRequestPayload decode(RegistryFriendlyByteBuf buf) {
        UUID requestId = buf.readUUID();
        Change change = switch (buf.readEnum(Kind.class)) {
            case QUERY -> new Query();
            case TOGGLE -> new Toggle(buf.readEnum(ManagedEvent.class), buf.readBoolean());
            case CHANCE -> new SetChance(buf.readDouble());
            case COOLDOWN -> new SetCooldown(buf.readVarInt());
        };
        return new AdminEventRequestPayload(requestId, change);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
