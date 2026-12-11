package top.csituka.youzaiworldcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 手册请求与分片同步；客户端只能请求自身状态、追踪及领取自身节点奖励。 */
@SuppressWarnings("null")
public final class GuideBookPackets {
    public static final int CHUNK_SIZE = top.csituka.youzaiworldcore.guidebook.GuideSnapshotAssembler.CHUNK_SIZE;
    public static final int MAX_PARTS = top.csituka.youzaiworldcore.guidebook.GuideSnapshotAssembler.MAX_PARTS;
    private GuideBookPackets() {}
    public record Action(String action, String node) implements CustomPacketPayload {
        public static final Type<Action> ID = new Type<>(Identifier.fromNamespaceAndPath("youzaiworldcore", "guide_book_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> { buf.writeUtf(value.action, 16); buf.writeUtf(value.node, 256); },
                buf -> new Action(buf.readUtf(16), buf.readUtf(256)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }
    public record Snapshot(long revision, int index, int count, String json) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(Identifier.fromNamespaceAndPath("youzaiworldcore", "guide_book_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> { buf.writeLong(value.revision); buf.writeVarInt(value.index); buf.writeVarInt(value.count); buf.writeUtf(value.json, CHUNK_SIZE); },
                buf -> new Snapshot(buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(CHUNK_SIZE)));
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }
}
