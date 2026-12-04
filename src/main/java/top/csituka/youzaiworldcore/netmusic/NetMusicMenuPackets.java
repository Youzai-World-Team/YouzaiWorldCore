package top.csituka.youzaiworldcore.netmusic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import top.csituka.youzaiworldcore.YouzaiworldCore;

/** 音乐菜单使用的服务端快照与操作协议。账号、密钥和播放地址不属于此协议。 */
@SuppressWarnings("null")
public final class NetMusicMenuPackets {
    public enum Action {
        VIEW, ON, OFF, SERVER, ROOM, PERSON, PLAY, PAUSE, NEXT, SEEK_BEGIN, SEEK_END,
        REMOVE_NUMBER, REMOVE_SONG, REMOVE_RANGE, REMOVE_ALL, SHARE_SONG, SHARE_PLAYLIST,
        CREATE, JOIN, SELECT, INVITE, RENAME, KICK, TRANSFER, DELETE_OWNED, ROOM_PERMISSION,
        ADMIN_ENABLE, ADMIN_ROOMS, ADMIN_PERMISSION, ADMIN_ROOM, ADMIN_PLAYER, ADMIN_DELETE
    }

    public record Request(int requestId, Action action, String context, String first, String second)
            implements CustomPacketPayload {
        public static final @NonNull Type<Request> ID = new Type<>(id("netmusic_menu_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.of((buf, v) -> {
            buf.writeVarInt(v.requestId);
            buf.writeVarInt(v.action.ordinal());
            buf.writeUtf(v.context, 48);
            buf.writeUtf(v.first, 256);
            buf.writeUtf(v.second, 64);
        }, buf -> {
            int id = buf.readVarInt();
            int action = buf.readVarInt();
            if (id <= 0 || action < 0 || action >= Action.values().length) {
                throw new IllegalArgumentException("音乐菜单请求无效");
            }
            return new Request(id, Action.values()[action], buf.readUtf(48), buf.readUtf(256), buf.readUtf(64));
        });

        @Override public @NonNull Type<Request> type() { return ID; }
    }

    public record QueueRow(MusicTrack track, boolean removable) {}
    public record RoomRow(String id, String name, boolean owned) {}

    public record View(boolean enabled, boolean listening, boolean roomsEnabled, boolean administrator,
                       String target, String selected, int operations, int serverRules, int roomRules,
                       int memberCount, List<String> members, List<RoomRow> rooms,
                       List<QueueRow> queue, List<MusicTrack> history) {
        public boolean permits(MusicOperation operation) { return allows(operations, operation); }
        public static boolean allows(int mask, MusicOperation operation) {
            return (mask & (1 << operation.ordinal())) != 0;
        }
    }

    public record Reply(int requestId, boolean failed, String message, View view) implements CustomPacketPayload {
        public static final @NonNull Type<Reply> ID = new Type<>(id("netmusic_menu_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Reply> STREAM_CODEC = StreamCodec.of((buf, result) -> {
            buf.writeVarInt(result.requestId);
            buf.writeBoolean(result.failed);
            buf.writeUtf(result.message, 2048);
            View v = result.view;
            buf.writeBoolean(v.enabled);
            buf.writeBoolean(v.listening);
            buf.writeBoolean(v.roomsEnabled);
            buf.writeBoolean(v.administrator);
            buf.writeUtf(v.target, 48);
            buf.writeUtf(v.selected, 48);
            buf.writeVarInt(v.operations);
            buf.writeVarInt(v.serverRules);
            buf.writeVarInt(v.roomRules);
            buf.writeVarInt(v.memberCount);
            buf.writeVarInt(v.members.size());
            for (String member : v.members) buf.writeUtf(member, 64);
            buf.writeVarInt(v.rooms.size());
            for (RoomRow r : v.rooms) {
                buf.writeUtf(r.id, 48); buf.writeUtf(r.name, 256); buf.writeBoolean(r.owned);
            }
            buf.writeVarInt(v.queue.size());
            for (QueueRow row : v.queue) {
                MusicTrack.encode(buf, row.track); buf.writeBoolean(row.removable);
            }
            buf.writeVarInt(v.history.size());
            for (MusicTrack track : v.history) MusicTrack.encode(buf, track);
        }, buf -> {
            int id = buf.readVarInt();
            boolean failed = buf.readBoolean();
            String message = buf.readUtf(2048);
            View view = new View(buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                    buf.readUtf(48), buf.readUtf(48), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), readList(buf, 30, b -> b.readUtf(64)),
                    readList(buf, 8, b -> new RoomRow(b.readUtf(48), b.readUtf(256), b.readBoolean())),
                    readList(buf, 20, b -> new QueueRow(MusicTrack.decode(b), b.readBoolean())),
                    readList(buf, 20, MusicTrack::decode));
            return new Reply(id, failed, message, view);
        });

        @Override public @NonNull Type<Reply> type() { return ID; }
    }

    private static <T> List<T> readList(RegistryFriendlyByteBuf buf, int maximum,
                                        Function<RegistryFriendlyByteBuf, T> read) {
        int size = buf.readVarInt();
        if (size < 0 || size > maximum) throw new IllegalArgumentException("音乐菜单列表长度无效");
        var entries = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) entries.add(read.apply(buf));
        return List.copyOf(entries);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, path);
    }

    private NetMusicMenuPackets() {}
}
