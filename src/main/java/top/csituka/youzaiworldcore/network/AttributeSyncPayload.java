package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import top.csituka.youzaiworldcore.YouzaiworldCore;

@SuppressWarnings("null")
public record AttributeSyncPayload(
        long skillPointsAvailable,
        int maxHealth,
        int healingAmplification,
        int miningSpeed,
        int movementSpeed,
        int luck,
        int jumpAmplitude,
        int oxygenConsumption,
        int satietyConsumption,
        long playerLevel
) implements CustomPacketPayload {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(
            YouzaiworldCore.MOD_ID, "attribute_sync");

    public static final Type<AttributeSyncPayload> TYPE = new Type<>(ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, AttributeSyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeLong(p.skillPointsAvailable);
                        buf.writeVarInt(p.maxHealth);
                        buf.writeVarInt(p.healingAmplification);
                        buf.writeVarInt(p.miningSpeed);
                        buf.writeVarInt(p.movementSpeed);
                        buf.writeVarInt(p.luck);
                        buf.writeVarInt(p.jumpAmplitude);
                        buf.writeVarInt(p.oxygenConsumption);
                        buf.writeVarInt(p.satietyConsumption);
                        buf.writeLong(p.playerLevel);
                    },
                    buf -> new AttributeSyncPayload(
                            buf.readLong(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readVarInt(),
                            buf.readLong()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
