package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.YouzaiworldCore;

@SuppressWarnings("null")
public record LevelExpSyncPayload(
        long level,
        long currentExp,
        long neededExp,
        long gainedExp,
        boolean leveledUp
) implements CustomPacketPayload {

    public static final Identifier LEVEL_EXP_SYNC_ID =
            Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "level_exp_sync");
    public static final CustomPacketPayload.Type<LevelExpSyncPayload> ID =
            new CustomPacketPayload.Type<>(LEVEL_EXP_SYNC_ID);

    public static final StreamCodec<RegistryFriendlyByteBuf, LevelExpSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeLong(payload.level);
                buf.writeLong(payload.currentExp);
                buf.writeLong(payload.neededExp);
                buf.writeLong(payload.gainedExp);
                buf.writeBoolean(payload.leveledUp);
            },
            buf -> new LevelExpSyncPayload(
                    buf.readLong(),
                    buf.readLong(),
                    buf.readLong(),
                    buf.readLong(),
                    buf.readBoolean()
            )
    );

    @Override
    @NonNull
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
