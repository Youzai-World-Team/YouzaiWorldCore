package top.csituka.youzaiworldcore.network;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;

/** S2C：在线维度列表与受管理维度显示名称；不公开种子和生成参数。 */
public record DimensionsPayload(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(String id, String name) {
        public Entry {
            if (id.length() > 128 || Identifier.tryParse(id) == null || name.length() > 128)
                throw new IllegalArgumentException("维度显示信息无效");
        }
    }

    public DimensionsPayload {
        entries = List.copyOf(entries);
    }

    public static final Type<DimensionsPayload> ID = new Type<>(
            Identifier.fromNamespaceAndPath("youzaiworldcore", "dimensions"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DimensionsPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public DimensionsPayload decode(RegistryFriendlyByteBuf buf) {
            int count = buf.readVarInt();
            if (count < 0 || count > 4096)
                throw new IllegalArgumentException("维度数量无效");
            var entries = new ArrayList<Entry>(count);
            for (int i = 0; i < count; i++)
                entries.add(new Entry(buf.readUtf(128), buf.readUtf(128)));
            return new DimensionsPayload(entries);
        }

        @SuppressWarnings("null")
        @Override
        public void encode(RegistryFriendlyByteBuf buf, DimensionsPayload value) {
            if (value.entries().size() > 4096)
                throw new IllegalArgumentException("维度数量超过同步上限");
            buf.writeVarInt(value.entries().size());
            for (var entry : value.entries()) {
                buf.writeUtf(entry.id(), 128);
                buf.writeUtf(entry.name(), 128);
            }
        }
    };

    @SuppressWarnings("null")
    @Override
    public CustomPacketPayload.@NonNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
