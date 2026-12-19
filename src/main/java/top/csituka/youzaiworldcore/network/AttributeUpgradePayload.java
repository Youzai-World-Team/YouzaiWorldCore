package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

@SuppressWarnings("null")
public record AttributeUpgradePayload(String attributeKey, boolean downgrade, long requestId) implements CustomPacketPayload {

    public AttributeUpgradePayload(String attributeKey, long requestId) {
        this(attributeKey, false, requestId);
    }

    public AttributeUpgradePayload(String attributeKey) {
        this(attributeKey, false, 0);
    }

    public static final Identifier ID = Identifier.fromNamespaceAndPath(
            YouzaiworldCore.MOD_ID, "attribute_upgrade");

    public static final Type<AttributeUpgradePayload> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, AttributeUpgradePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.attributeKey);
                        buf.writeBoolean(p.downgrade);
                        buf.writeLong(p.requestId);
                    },
                    buf -> new AttributeUpgradePayload(buf.readUtf(), buf.readBoolean(), buf.readLong())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
