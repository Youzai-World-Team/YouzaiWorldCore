package top.csituka.youzaiworldcore.network;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import org.joml.Vector3fc;
import top.csituka.youzaiworldcore.YouzaiworldCore;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** 云渡门实景协议。令牌只标记一次客户端订阅，目标维度和范围完全由服务端确定。 */
@SuppressWarnings("null")
public final class CloudGatePackets {
    public static final int DISTANCE = 48;
    public static final int MAX_VIEWS = 2;
    public static final int RADIUS = 4;
    public static final int SIDE = 2 * RADIUS + 1;
    public static final int MAX_COLUMN_BYTES = 512 * 1024;
    /** 服务端先发送中心九列，客户端也按相同顺序烘焙和揭开门面。 */
    public static final List<Integer> COLUMN_ORDER = IntStream.range(0, SIDE * SIDE).boxed()
            .sorted(Comparator.comparingInt(i -> Math.max(Math.abs(i % SIDE - RADIUS), Math.abs(i / SIDE - RADIUS))))
            .toList();

    private CloudGatePackets() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, "cloud_gate_" + name));
    }

    /** 订阅、续订或结束观看本地的一扇门。 */
    public record Watch(BlockPos source, int token, boolean active) implements CustomPacketPayload {
        public static final Type<Watch> ID = id("watch");
        public static final StreamCodec<RegistryFriendlyByteBuf, Watch> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeBlockPos(value.source);
                    buf.writeInt(value.token);
                    buf.writeBoolean(value.active);
                }, buf -> new Watch(buf.readBlockPos(), buf.readInt(), buf.readBoolean()));
        @Override public Type<Watch> type() { return ID; }
    }

    /** 配对结果和出口处的天色。环境更新先于对应的区块列发送。 */
    public record View(int token, BlockPos exit, Direction facing, Vector3fc sky, Vector3fc fog,
                       float sunAngle, MoonPhase moon, float rain, float cloudHeight) implements CustomPacketPayload {
        public static final Type<View> ID = id("view");
        public static final StreamCodec<RegistryFriendlyByteBuf, View> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeInt(value.token);
                    buf.writeBlockPos(value.exit);
                    EnumBufs.write(buf, value.facing);
                    FriendlyByteBuf.writeVector3f(buf, value.sky);
                    FriendlyByteBuf.writeVector3f(buf, value.fog);
                    buf.writeFloat(value.sunAngle);
                    EnumBufs.write(buf, value.moon);
                    buf.writeFloat(value.rain);
                    buf.writeFloat(value.cloudHeight);
                }, buf -> new View(buf.readInt(), buf.readBlockPos(), EnumBufs.read(buf, Direction.class),
                        buf.readVector3f(), buf.readVector3f(), buf.readFloat(), EnumBufs.read(buf, MoonPhase.class),
                        buf.readFloat(), buf.readFloat()));
        @Override public Type<View> type() { return ID; }
    }

    /** 一次解码后只读，供后台构建地形和邻接面。 */
    public record Section(LevelChunkSection blocks, DataLayer sky, DataLayer block) {}

    /** 一列连续的区块分节，只包含方块、群系、天空光和方块光。 */
    public record Column(int token, ChunkPos pos, int bottom, byte[] data) implements CustomPacketPayload {
        public static final Type<Column> ID = id("column");
        public static final StreamCodec<RegistryFriendlyByteBuf, Column> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeInt(value.token);
                    buf.writeChunkPos(value.pos);
                    buf.writeInt(value.bottom);
                    buf.writeByteArray(value.data);
                }, buf -> new Column(buf.readInt(), buf.readChunkPos(), buf.readInt(), buf.readByteArray(MAX_COLUMN_BYTES)));
        @Override public Type<Column> type() { return ID; }

        /** 订阅仍有效时，使用当前连接同步的注册表解析分节。 */
        public Section[] decode(PalettedContainerFactory factory) {
            var buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            try {
                int count = buf.readUnsignedByte();
                if (count < 1 || count > SIDE) throw new DecoderException("云渡门分节数量异常");
                var sections = new Section[count];
                for (int i = 0; i < count; i++) {
                    var blocks = new LevelChunkSection(factory);
                    blocks.read(buf);
                    sections[i] = new Section(blocks, light(buf), light(buf));
                }
                if (buf.isReadable()) throw new DecoderException("云渡门区块列有多余数据");
                return sections;
            } finally {
                buf.release();
            }
        }

        private static DataLayer light(FriendlyByteBuf buf) {
            int value = buf.readUnsignedByte();
            if (value < 16) return new DataLayer(value);
            if (value != 16) throw new DecoderException("云渡门光照格式异常");
            byte[] bytes = new byte[DataLayer.SIZE];
            buf.readBytes(bytes);
            return new DataLayer(bytes);
        }
    }
}
