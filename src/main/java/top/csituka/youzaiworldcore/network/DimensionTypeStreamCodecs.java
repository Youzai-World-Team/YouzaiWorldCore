package top.csituka.youzaiworldcore.network;

import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * 原版维度 JSON 允许内联 type，而原版重生包只接受注册表引用。
 * 保留注册类型的原版协议，仅为内联类型增加 -1 标记和原版 NETWORK_CODEC 内容。
 */
public final class DimensionTypeStreamCodecs {
    private DimensionTypeStreamCodecs() { }

    public static StreamCodec<RegistryFriendlyByteBuf, Holder<DimensionType>> extend(
            StreamCodec<RegistryFriendlyByteBuf, Holder<DimensionType>> original) {
        var direct = ByteBufCodecs.fromCodecWithRegistries(DimensionType.NETWORK_CODEC);
        return new StreamCodec<>() {
            @Override public Holder<DimensionType> decode(RegistryFriendlyByteBuf buf) {
                int start = buf.readerIndex();
                if (buf.readVarInt() == -1) return Holder.direct(direct.decode(buf));
                buf.readerIndex(start);
                return original.decode(buf);
            }
            @Override public void encode(RegistryFriendlyByteBuf buf, Holder<DimensionType> value) {
                if (value.kind() == Holder.Kind.DIRECT) { buf.writeVarInt(-1); direct.encode(buf, value.value()); }
                else original.encode(buf, value);
            }
        };
    }
}
