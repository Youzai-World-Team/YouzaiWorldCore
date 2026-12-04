package top.csituka.youzaiworldcore.netmusic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 音乐模块的同步与输入协议。所有鉴权数据都在外部服务的客户端代码中处理。 */
@SuppressWarnings("null")
public final class NetMusicPackets {
    private NetMusicPackets() {
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.@NonNull Type<T> id(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, path));
    }

    /** 一份作用域的播放时钟快照。 */
    public record State(boolean enabled, boolean listening, String target, @Nullable MusicTrack track,
                        long occurrence, long seekRevision, long positionMs, boolean playing, boolean canAdd)
            implements CustomPacketPayload {
        public static final @NonNull Type<State> ID = id("netmusic_state");
        public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeBoolean(value.enabled);
                    buf.writeBoolean(value.listening);
                    buf.writeUtf(value.target, 48);
                    buf.writeBoolean(value.track != null);
                    if (value.track != null) MusicTrack.encode(buf, value.track);
                    buf.writeVarLong(value.occurrence);
                    buf.writeVarLong(value.seekRevision);
                    buf.writeVarLong(value.positionMs);
                    buf.writeBoolean(value.playing);
                    buf.writeBoolean(value.canAdd);
                },
                buf -> new State(buf.readBoolean(), buf.readBoolean(), buf.readUtf(48),
                        buf.readBoolean() ? MusicTrack.decode(buf) : null, buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                        buf.readBoolean(), buf.readBoolean()));

        @Override
        public @NonNull Type<State> type() { return ID; }
    }

    /** 一批待播歌曲中的一段。服务端收到最后一段时才加入队列。 */
    public record QueuePart(UUID batch, String target, int part, boolean last, List<MusicTrack> tracks)
            implements CustomPacketPayload {
        public static final int PART_SIZE = 24;
        public static final @NonNull Type<QueuePart> ID = id("netmusic_queue_part");
        public static final StreamCodec<RegistryFriendlyByteBuf, QueuePart> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.batch);
                    buf.writeUtf(value.target, 48);
                    buf.writeVarInt(value.part);
                    buf.writeBoolean(value.last);
                    buf.writeVarInt(value.tracks.size());
                    for (MusicTrack track : value.tracks) MusicTrack.encode(buf, track);
                },
                buf -> {
                    UUID batch = buf.readUUID();
                    String target = buf.readUtf(48);
                    int part = buf.readVarInt();
                    boolean last = buf.readBoolean();
                    int count = buf.readVarInt();
                    if (count < 1 || count > PART_SIZE) throw new IllegalArgumentException("歌曲分包长度无效");
                    List<MusicTrack> tracks = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) tracks.add(MusicTrack.decode(buf));
                    return new QueuePart(batch, target, part, last, List.copyOf(tracks));
                });

        @Override
        public @NonNull Type<QueuePart> type() { return ID; }
    }

    /** 仅发送给邀请对象的临时房间邀请。 */
    public record Invite(UUID token, String room, String inviter, boolean active) implements CustomPacketPayload {
        public static final int MAX_ROOM_NAME = 256;
        public static final @NonNull Type<Invite> ID = id("netmusic_invite");
        public static final StreamCodec<RegistryFriendlyByteBuf, Invite> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.token);
                    buf.writeUtf(value.room, MAX_ROOM_NAME);
                    buf.writeUtf(value.inviter, 64);
                    buf.writeBoolean(value.active);
                },
                buf -> new Invite(buf.readUUID(), buf.readUtf(MAX_ROOM_NAME), buf.readUtf(64), buf.readBoolean()));

        @Override
        public @NonNull Type<Invite> type() { return ID; }
    }

    public record InviteReply(UUID token, boolean accepted) implements CustomPacketPayload {
        public static final @NonNull Type<InviteReply> ID = id("netmusic_invite_reply");
        public static final StreamCodec<RegistryFriendlyByteBuf, InviteReply> STREAM_CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.token);
                    buf.writeBoolean(value.accepted);
                },
                buf -> new InviteReply(buf.readUUID(), buf.readBoolean()));

        @Override
        public @NonNull Type<InviteReply> type() { return ID; }
    }
}
