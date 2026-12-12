package top.csituka.youzaiworldcore.netmusic;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.JsonFileStore;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.*;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.Invite;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.InviteReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.QueuePart;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets.State;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 服务端维护三种作用域的权威状态，仅转发歌曲资料、时钟及邀请。 */
@SuppressWarnings("null")
public final class NetMusicServer {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.SERVER.module("NetMusic");
    private static final String MODULE = GlobalSettings.NET_MUSIC_MODULE;
    private static final Gson GSON = new Gson();
    private static final int MAX_OWNED = 3;
    private static final int MAX_JOINED = 5;
    private static final int MAX_PLAYLIST_TRACKS = 100_000;
    private static final long BATCH_TIMEOUT_MS = 30_000;
    private static final long SYNC_PERIOD_MS = 4_000;
    private static final long SAVE_PERIOD_MS = 5_000;
    private static NetMusicServer running;

    enum Scope { SERVER, ROOM, PERSON }

    private static final class Listener {
        String name = "";
        Scope scope = Scope.SERVER;
        String selectedRoom;
        String listeningRoom;
        boolean enabled = true;
        MusicPlayback personal = new MusicPlayback();
    }

    private static final class Room {
        String name;
        UUID owner;
        LinkedHashSet<UUID> members = new LinkedHashSet<>();
        EnumMap<MusicOperation, Boolean> permissions = new EnumMap<>(MusicOperation.class);
        MusicPlayback playback = new MusicPlayback();
    }

    private static final class Data {
        boolean enabled = true;
        boolean roomsEnabled = true;
        long nextRoomId = 1;
        MusicPlayback global = new MusicPlayback();
        Map<String, Room> rooms = new LinkedHashMap<>();
        Map<UUID, Listener> listeners = new HashMap<>();
        EnumMap<MusicOperation, Boolean> permissions = new EnumMap<>(MusicOperation.class);
    }

    private record Invitation(String room, UUID inviter, UUID recipient) {
    }

    private static final class Batch {
        final UUID id;
        final String target;
        final long expiresAt;
        final ArrayList<MusicTrack> tracks = new ArrayList<>();
        int nextPart;

        Batch(QueuePart first, long now) {
            id = first.batch();
            target = first.target();
            expiresAt = now + BATCH_TIMEOUT_MS;
        }
    }

    private final MinecraftServer server;
    private final JsonFileStore store;
    private final Data data;
    private final Map<UUID, Invitation> invitations = new HashMap<>();
    private final Map<UUID, Batch> batches = new HashMap<>();
    private final Map<UUID, Long> lastMenuView = new HashMap<>();
    private final Map<UUID, State> snapshots = new HashMap<>();
    private long lastSync;
    private long lastSave;

    private NetMusicServer(MinecraftServer server) {
        this.server = server;
        store = new JsonFileStore(ModPaths.worldDataFile(server, MODULE));
        store.setDefaultsWriter(() -> {
            store.putSection(MODULE, GSON.toJsonTree(new Data()).getAsJsonObject());
            store.saveAtomically();
        });
        store.loadOrCreateDefaults();
        Data loaded;
        try {
            loaded = GSON.fromJson(store.section(MODULE).raw(), Data.class);
            if (loaded == null || loaded.global == null || loaded.rooms == null || loaded.listeners == null
                    || loaded.permissions == null || loaded.nextRoomId < 1) {
                throw new JsonParseException("音乐数据缺少必需字段");
            }
        } catch (JsonParseException e) {
            store.fail(MODULE, "无法读取音乐数据", e);
            throw e;
        }
        data = loaded;
        lastSync = lastSave = now();
        LOG.info("已加载 {} 个音乐房间", data.rooms.size());
    }

    /** 绑定服务端生命周期。网络接收器在 ModNetworking 注册。 */
    public static void initialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> running = new NetMusicServer(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            NetMusicServer music = get(server);
            music.advance();
            music.save();
            running = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (running != null && running.server == server) running.tick();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, _, server) -> {
            NetMusicServer music = get(server);
            ServerPlayer player = handler.getPlayer();
            Listener listener = music.listener(player);
            listener.name = player.getScoreboardName();
            listener.personal.reanchor(now());
            music.sync(player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (running != null && running.server == server) running.disconnect(handler.getPlayer());
        });
    }

    static NetMusicServer get(MinecraftServer server) {
        if (running == null || running.server != server) throw new IllegalStateException("音乐模块尚未就绪");
        return running;
    }

    private static long now() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    private Listener listener(ServerPlayer player) {
        return data.listeners.computeIfAbsent(player.getUUID(), _ -> new Listener());
    }

    private boolean eligible(ServerPlayer player) {
        return AuthPlayerHelper.canSkipAuth(player) || AuthPlayerHelper.isAuthenticated(player);
    }

    private void requireEnabled(ServerPlayer player) {
        if (!data.enabled) throw new IllegalStateException("管理员已禁用音乐模块");
        if (!eligible(player)) throw new IllegalStateException("请先登录 Minecraft 服务器");
    }

    private Listener requireListening(ServerPlayer player) {
        requireEnabled(player);
        Listener listener = listener(player);
        if (!listener.enabled) throw new IllegalStateException("你的音乐模块已关闭，请使用 /netmusic on");
        return listener;
    }

    private boolean roomActive(Listener listener) {
        return data.roomsEnabled && listener.scope == Scope.ROOM && data.rooms.containsKey(listener.listeningRoom);
    }

    private Scope scope(Listener listener) {
        return listener.scope == Scope.ROOM && !roomActive(listener) ? Scope.SERVER : listener.scope;
    }

    private String target(Listener listener) {
        return switch (scope(listener)) {
            case SERVER -> "server";
            case PERSON -> "person";
            case ROOM -> "room:" + listener.listeningRoom;
        };
    }

    private MusicPlayback playback(Listener listener) {
        return switch (scope(listener)) {
            case SERVER -> data.global;
            case PERSON -> listener.personal;
            case ROOM -> data.rooms.get(listener.listeningRoom).playback;
        };
    }

    private boolean permitted(ServerPlayer player, Listener listener, MusicOperation op) {
        return switch (scope(listener)) {
            case SERVER -> data.permissions.getOrDefault(op, op.serverDefault);
            case PERSON -> true;
            case ROOM -> {
                Room room = data.rooms.get(listener.listeningRoom);
                yield room.owner.equals(player.getUUID()) || room.permissions.getOrDefault(op, op.roomDefault);
            }
        };
    }

    private void checkOperation(ServerPlayer player, Listener listener, MusicOperation op) {
        if (!permitted(player, listener, op)) {
            throw new IllegalStateException("当前作用域不允许你执行 " + op.command);
        }
    }

    private boolean advance() {
        long now = now();
        boolean changed = data.global.update(now, data.enabled);
        for (Room room : data.rooms.values()) changed |= room.playback.update(now, data.enabled && data.roomsEnabled);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Listener listener = listener(player);
            changed |= listener.personal.update(now, data.enabled && listener.enabled
                    && listener.scope == Scope.PERSON && eligible(player));
        }
        return changed;
    }

    private void tick() {
        boolean changed = advance();
        long now = now();
        if (changed) save();
        if (changed || now - lastSync >= SYNC_PERIOD_MS) {
            lastSync = now;
            syncAll();
            batches.values().removeIf(batch -> batch.expiresAt <= now);
        }
        if (now - lastSave >= SAVE_PERIOD_MS && data.enabled
                && (data.global.playing() || (data.roomsEnabled && data.rooms.values().stream()
                        .anyMatch(room -> room.playback.playing()))
                        || server.getPlayerList().getPlayers().stream()
                                .anyMatch(player -> {
                                    Listener listener = listener(player);
                                    return listener.enabled && listener.scope == Scope.PERSON
                                            && listener.personal.playing() && eligible(player);
                                }))) {
            save();
        }
    }

    private void disconnect(ServerPlayer player) {
        UUID id = player.getUUID();
        batches.remove(id);
        snapshots.remove(id);
        lastMenuView.remove(id);
        withdrawMatching(id, null);
        save();
    }

    private void save() {
        store.putSection(MODULE, GSON.toJsonTree(data).getAsJsonObject());
        store.saveAtomically();
        lastSave = now();
    }

    private void changed() {
        save();
        syncAll();
    }

    private void syncAll() {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) sync(player);
    }

    private void sync(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, State.ID)) return;
        Listener listener = listener(player);
        MusicPlayback playback = playback(listener);
        boolean enabled = data.enabled && eligible(player);
        boolean listening = enabled && listener.enabled;
        State snapshot = new State(enabled, listening, target(listener), listening ? playback.current() : null,
                listening ? playback.occurrence() : 0, listening ? playback.seekRevision() : 0,
                listening ? playback.positionMs() : 0,
                listening && playback.playing(), listening && permitted(player, listener, MusicOperation.ADD));
        if (!snapshot.equals(snapshots.put(player.getUUID(), snapshot))) ServerPlayNetworking.send(player, snapshot);
    }

    String currentScope(ServerPlayer player) {
        Listener listener = requireListening(player);
        return "当前收听作用域：" + target(listener);
    }

    String switchScope(ServerPlayer player, Scope requested) {
        Listener listener = requireListening(player);
        advance();
        if (requested == Scope.ROOM) {
            requireRooms();
            Room room = data.rooms.get(listener.selectedRoom);
            if (room == null || !room.members.contains(player.getUUID())) {
                throw new IllegalStateException("请先用 /netmusic room switch <房间ID> 选定已加入的房间");
            }
            listener.listeningRoom = listener.selectedRoom;
        } else {
            listener.listeningRoom = null;
        }
        listener.scope = requested;
        listener.personal.reanchor(now());
        batches.remove(player.getUUID());
        changed();
        return currentScope(player);
    }

    String setListening(ServerPlayer player, boolean value) {
        requireEnabled(player);
        advance();
        Listener listener = listener(player);
        listener.enabled = value;
        listener.personal.reanchor(now());
        if (!value) {
            batches.remove(player.getUUID());
            withdrawMatching(player.getUUID(), null);
        }
        changed();
        return value ? "已开启你的音乐模块" : "已关闭你的音乐模块";
    }

    String status(ServerPlayer player) {
        Listener listener = requireListening(player);
        advance();
        MusicPlayback playback = playback(listener);
        MusicTrack track = playback.current();
        if (track == null) {
            return currentScope(player) + (playback.hasPending() ? "，有歌曲待播，请使用 /netmusic play" : "，当前没有歌曲");
        }
        return currentScope(player) + "，" + (playback.playing() ? "正在播放 " : "已暂停 ")
                + track.description() + "，进度 " + MusicTrack.formatTime(playback.positionMs());
    }

    List<String> list(ServerPlayer player, boolean history) {
        Listener listener = requireListening(player);
        checkOperation(player, listener, MusicOperation.LIST);
        advance();
        MusicPlayback playback = playback(listener);
        List<MusicTrack> tracks = history ? playback.history()
                : playback.displayedQueue().stream().map(MusicPlayback.Entry::track).toList();
        List<String> lines = new ArrayList<>(tracks.size() + 1);
        lines.add(tracks.isEmpty() ? (history ? "暂无播放历史" : "播放列表为空") :
                (history ? "最近播放" : "待播列表") + " · " + target(listener));
        for (int i = 0; i < tracks.size(); i++) {
            lines.add("[" + (i + 1) + "] " + tracks.get(i).description());
        }
        return lines;
    }

    String control(ServerPlayer player, MusicOperation operation, long offset, boolean fromEnd) {
        Listener listener = requireListening(player);
        checkOperation(player, listener, operation);
        advance();
        MusicPlayback playback = playback(listener);
        if (playback.current() == null && (operation != MusicOperation.PLAY || !playback.hasPending())) {
            throw new IllegalStateException("当前没有歌曲");
        }
        switch (operation) {
            case PLAY -> playback.play();
            case PAUSE -> playback.pause();
            case NEXT -> playback.next();
            case PROGRESS -> playback.seek(fromEnd ? playback.current().durationMs() - offset : offset);
            default -> throw new IllegalArgumentException("未知播放控制");
        }
        changed();
        return status(player);
    }

    String remove(ServerPlayer player, long songId, int first, int last) {
        return remove(player, songId, first, last, 0);
    }

    private String remove(ServerPlayer player, long songId, int first, int last, long expectedId) {
        Listener listener = requireListening(player);
        checkOperation(player, listener, MusicOperation.REMOVE);
        advance();
        MusicPlayback playback = playback(listener);
        UUID actor = player.getUUID();
        boolean ownOnly = scope(listener) == Scope.SERVER;
        if (expectedId > 0) {
            var rows = playback.displayedQueue();
            if (first > rows.size() || rows.get(first - 1).track().id() != expectedId) {
                throw new IllegalStateException("待播列表已更改，请刷新后重试");
            }
        }
        int[] index = {0};
        int removed = playback.remove(entry -> {
            int number = ++index[0];
            boolean selected = songId != 0 ? songId == entry.track().id() : first <= number && number <= last;
            return selected && (!ownOnly || actor.equals(entry.addedBy()));
        });
        if (removed == 0) throw new IllegalStateException(ownOnly
                ? "没有找到可移除的歌曲。全服模式下只能移除自己添加的歌曲" : "没有找到要移除的待播歌曲");
        changed();
        return "已移除 " + removed + " 首待播歌曲";
    }

    /** 验证发送玩家、作用域、分包顺序与权限，最后一包才提交队列。 */
    public static void receiveQueue(ServerPlayer player, QueuePart part) {
        NetMusicServer music = running;
        if (music == null || music.server != player.level().getServer() || player.hasDisconnected()) return;
        try {
            music.addPart(player, part);
        } catch (IllegalArgumentException | IllegalStateException e) {
            music.queueFeedback(player, java.util.Objects.toString(e.getMessage(), "加歌请求失败"), true);
        }
    }

    private void addPart(ServerPlayer player, QueuePart part) {
        UUID actor = player.getUUID();
        Listener listener = requireListening(player);
        checkOperation(player, listener, MusicOperation.ADD);
        if (!target(listener).equals(part.target())) throw new IllegalStateException("收听作用域已切换，请重新加歌");
        long now = now();
        Batch batch = part.part() == 0 ? new Batch(part, now) : batches.get(actor);
        if (batch == null || batch.expiresAt <= now || !batch.id.equals(part.batch())
                || !batch.target.equals(part.target()) || batch.nextPart != part.part()) {
            batches.remove(actor);
            throw new IllegalStateException("加歌请求不完整，请重新加歌");
        }
        if (batch.tracks.size() + part.tracks().size() > MAX_PLAYLIST_TRACKS) {
            batches.remove(actor);
            throw new IllegalArgumentException("歌单超过网易云支持的曲目数量");
        }
        batch.tracks.addAll(part.tracks());
        batch.nextPart++;
        if (!part.last()) {
            batches.put(actor, batch);
            return;
        }
        batches.remove(actor);
        advance();
        playback(listener).add(actor, batch.tracks, scope(listener) == Scope.SERVER);
        changed();
        queueFeedback(player, "已添加 " + batch.tracks.size() + " 首歌曲到 " + part.target(), false);
    }

    private void queueFeedback(ServerPlayer player, String message, boolean failed) {
        tell(player, message);
        if (ServerPlayNetworking.canSend(player, Reply.ID)) {
            ServerPlayNetworking.send(player, new Reply(0, failed, message, menuView(player)));
        }
    }

    /** 处理菜单请求。所有写入复用指令使用的服务端权限与状态操作。 */
    public static void receiveMenu(ServerPlayer player, Request request) {
        if (player.hasDisconnected() || !ServerPlayNetworking.canSend(player, Reply.ID)) return;
        NetMusicServer music = running;
        if (music == null || music.server != player.level().getServer()) return;
        if (request.action() == Action.VIEW) {
            long now = now();
            Long last = music.lastMenuView.get(player.getUUID());
            if (last != null && now - last < 200) return;
            music.lastMenuView.put(player.getUUID(), now);
        }
        String message;
        boolean failed = false;
        try {
            message = music.menuAction(player, request);
        } catch (IllegalArgumentException | IllegalStateException e) {
            message = Objects.toString(e.getMessage(), "音乐操作失败");
            failed = true;
        }
        if (message.length() > 2048) message = message.substring(0, 2047) + "…";
        ServerPlayNetworking.send(player, new Reply(request.requestId(), failed, message, music.menuView(player)));
    }

    private boolean menuAdmin(ServerPlayer player) {
        return eligible(player) && NetMusicServerCommand.canAdmin(player.createCommandSourceStack());
    }

    /** 返回经服务端鉴权的候选玩家。执行操作时会再次检查权限及目标。 */
    public static void receivePlayerPicker(ServerPlayer player, PlayerPickerRequest request) {
        if (player.hasDisconnected() || !ServerPlayNetworking.canSend(player, PlayerPickerReply.ID)) return;
        NetMusicServer music = running;
        if (music == null || music.server != player.level().getServer()) return;
        PlayerPickerReply reply;
        try {
            String query = request.query().strip().toLowerCase(Locale.ROOT);
            var players = music.pickerCandidates(player, request)
                    .filter(id -> top.csituka.youzaiworldcore.invisibility.InvisibilityManager.canSee(player, id))
                    .map(music::playerRow)
                    .filter(row -> row.name().toLowerCase(Locale.ROOT).contains(query) || row.id().toString().startsWith(query))
                    .sorted(Comparator.comparing(PlayerRow::name, String.CASE_INSENSITIVE_ORDER).thenComparing(PlayerRow::id))
                    .skip((long) request.page() * request.pageSize())
                    .limit(request.pageSize() + 1L)
                    .toList();
            boolean more = players.size() > request.pageSize();
            reply = new PlayerPickerReply(request.requestId(), "",
                    more ? players.subList(0, request.pageSize()) : players, more);
        } catch (IllegalArgumentException | IllegalStateException e) {
            reply = new PlayerPickerReply(request.requestId(), Objects.toString(e.getMessage(), "无法获取玩家名单"), List.of(), false);
        }
        ServerPlayNetworking.send(player, reply);
    }

    private Stream<UUID> pickerCandidates(ServerPlayer player, PlayerPickerRequest request) {
        return switch (request.action()) {
            case INVITE, KICK, TRANSFER -> {
                Room room = menuOwnedRoom(player, request.room());
                if (request.action() == Action.INVITE) {
                    yield onlinePlayers().filter(target -> !room.members.contains(target.getUUID())
                            && ServerPlayNetworking.canSend(target, Invite.ID)).map(ServerPlayer::getUUID);
                }
                yield otherMembers(room);
            }
            case SHARE_SONG, SHARE_PLAYLIST -> {
                requireListening(player);
                yield onlinePlayers().map(ServerPlayer::getUUID);
            }
            case ADMIN_PLAYER -> {
                if (!menuAdmin(player)) throw new IllegalStateException("只有服务器管理员可以执行该操作");
                yield knownPlayers();
            }
            default -> throw new IllegalArgumentException("该操作无需选择玩家");
        };
    }

    Stream<String> playerSuggestions(CommandSourceStack source, Action action) {
        Stream<UUID> players;
        try {
            if (action == Action.ADMIN_PLAYER) {
                if (!NetMusicServerCommand.canAdmin(source)) return Stream.empty();
                players = knownPlayers();
            } else {
                players = otherMembers(getRoom(selectedOwned(source.getPlayerOrException())));
            }
        } catch (CommandSyntaxException | IllegalArgumentException | IllegalStateException e) {
            return Stream.empty();
        }
        // 补全的同名记录用 UUID 区分，优先顺序和 playerId 一致。
        Map<String, UUID> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        server.getPlayerList().getPlayers().forEach(player -> names.put(player.getScoreboardName(), player.getUUID()));
        data.listeners.forEach((id, listener) -> names.putIfAbsent(listener.name, id));
        return players.map(this::playerRow)
                .map(row -> row.id().equals(names.get(row.name())) ? row.name() : row.id().toString());
    }

    private Stream<ServerPlayer> onlinePlayers() {
        return server.getPlayerList().getPlayers().stream().filter(this::eligible)
                .filter(player -> !top.csituka.youzaiworldcore.invisibility.InvisibilityManager.isInvisible(player))
                .filter(player -> {
            Listener state = data.listeners.get(player.getUUID());
            return state == null || state.enabled;
        });
    }

    private Stream<UUID> knownPlayers() {
        return Stream.concat(server.getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID),
                data.listeners.keySet().stream()).distinct();
    }

    private static Stream<UUID> otherMembers(Room room) {
        return room.members.stream().filter(id -> !id.equals(room.owner));
    }

    private PlayerRow playerRow(UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        return new PlayerRow(id, online == null ? playerName(id) : online.getScoreboardName(), online != null);
    }

    private View menuView(ServerPlayer player) {
        Listener listener = listener(player);
        UUID actor = player.getUUID();
        boolean enabled = data.enabled && eligible(player);
        boolean active = enabled && listener.enabled;
        boolean admin = menuAdmin(player);
        String selected = listener.selectedRoom == null ? "" : listener.selectedRoom;
        Room selectedRoom = active && data.roomsEnabled ? data.rooms.get(selected) : null;
        Room room = selectedRoom != null && selectedRoom.members.contains(actor) ? selectedRoom : null;
        List<RoomRow> rooms = active && data.roomsEnabled ? data.rooms.entrySet().stream()
                .filter(entry -> entry.getValue().members.contains(actor)).limit(MAX_OWNED + MAX_JOINED)
                .map(entry -> new RoomRow(entry.getKey(), entry.getValue().name, entry.getValue().owner.equals(actor)))
                .toList() : List.of();
        int operations = active ? operationMask(op -> permitted(player, listener, op)) : 0;
        boolean canList = View.allows(operations, MusicOperation.LIST);
        boolean canRemove = View.allows(operations, MusicOperation.REMOVE);
        boolean ownOnly = scope(listener) == Scope.SERVER;
        MusicPlayback playback = playback(listener);
        return new View(enabled, active, data.roomsEnabled, admin, target(listener), selected, operations,
                admin ? operationMask(op -> data.permissions.getOrDefault(op, op.serverDefault)) : 0,
                room == null ? 0 : operationMask(op -> room.permissions.getOrDefault(op, op.roomDefault)),
                room == null ? 0 : room.members.size(),
                room == null ? List.of() : room.members.stream().limit(30).map(this::playerName).toList(),
                rooms, canList ? playback.displayedQueue().stream().map(entry ->
                        new QueueRow(entry.track(), canRemove && (!ownOnly || actor.equals(entry.addedBy())))).toList()
                        : List.of(),
                canList ? playback.history() : List.of());
    }

    private static int operationMask(java.util.function.Predicate<MusicOperation> allowed) {
        int mask = 0;
        for (MusicOperation op : MusicOperation.values()) {
            if (allowed.test(op)) mask |= 1 << op.ordinal();
        }
        return mask;
    }

    private String menuAction(ServerPlayer player, Request request) {
        String first = request.first().strip();
        String second = request.second().strip();
        switch (request.action()) {
            case PLAY, PAUSE, NEXT, SEEK_BEGIN, SEEK_END, REMOVE_NUMBER, REMOVE_SONG, REMOVE_RANGE, REMOVE_ALL -> {
                if (!target(requireListening(player)).equals(request.context())) {
                    throw new IllegalStateException("收听范围已切换，请刷新后重试");
                }
            }
            case INVITE, RENAME, KICK, TRANSFER, DELETE_OWNED, ROOM_PERMISSION ->
                    menuOwnedRoom(player, request.context());
            case ADMIN_ENABLE, ADMIN_ROOMS, ADMIN_PERMISSION, ADMIN_ROOM, ADMIN_PLAYER, ADMIN_DELETE -> {
                if (!menuAdmin(player)) throw new IllegalStateException("只有服务器管理员可以执行该操作");
            }
            default -> { }
        }
        return switch (request.action()) {
            case VIEW -> "";
            case ON -> setListening(player, true);
            case OFF -> setListening(player, false);
            case SERVER -> switchScope(player, Scope.SERVER);
            case PERSON -> switchScope(player, Scope.PERSON);
            case ROOM -> switchScope(player, Scope.ROOM);
            case PLAY -> control(player, MusicOperation.PLAY, 0, false);
            case PAUSE -> control(player, MusicOperation.PAUSE, 0, false);
            case NEXT -> control(player, MusicOperation.NEXT, 0, false);
            case SEEK_BEGIN, SEEK_END -> control(player, MusicOperation.PROGRESS,
                    NetMusicServerCommand.parseTime(first), request.action() == Action.SEEK_END);
            case REMOVE_NUMBER -> {
                int index = positiveNumber(first);
                yield remove(player, 0, index, index, positiveId(second));
            }
            case REMOVE_SONG -> remove(player, positiveId(first), 0, 0);
            case REMOVE_RANGE -> {
                int from = positiveNumber(first);
                int to = positiveNumber(second);
                if (to < from) throw new IllegalArgumentException("终止序号不能小于起始序号");
                yield remove(player, 0, from, to);
            }
            case REMOVE_ALL -> remove(player, 0, 1, Integer.MAX_VALUE);
            case SHARE_SONG, SHARE_PLAYLIST -> share(player, playerId(second), positiveId(first),
                    request.action() == Action.SHARE_PLAYLIST);
            case CREATE -> create(player, first);
            case JOIN -> join(player, first);
            case SELECT -> select(player, first.isEmpty() ? "null" : first);
            case INVITE -> invite(player, playerId(first));
            case RENAME -> rename(player, first);
            case KICK -> kick(player, playerId(first));
            case TRANSFER -> transfer(player, playerId(first));
            case DELETE_OWNED -> deleteOwned(player);
            case ROOM_PERMISSION -> setRoomPermission(player, MusicOperation.valueOf(first), flag(second));
            case ADMIN_ENABLE -> setEnabled(flag(first));
            case ADMIN_ROOMS -> setRoomsEnabled(flag(first));
            case ADMIN_PERMISSION -> setPermission(MusicOperation.valueOf(first), flag(second));
            case ADMIN_ROOM -> inspectRoom(first);
            case ADMIN_PLAYER -> String.join("\n", roomsFor(playerId(first)));
            case ADMIN_DELETE -> deleteRoom(first, true, player.getUUID());
        };
    }

    private static int positiveNumber(String value) {
        long number = positiveId(value);
        if (number > Integer.MAX_VALUE) throw new IllegalArgumentException("序号超出范围");
        return (int) number;
    }

    private static long positiveId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) return id;
        } catch (NumberFormatException ignored) {
            // 统一显示易读的输入错误。
        }
        throw new IllegalArgumentException("请输入正整数 ID 或序号");
    }

    private static boolean flag(String value) {
        return switch (value) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("无效的权限设置");
        };
    }

    // ===== 房间与邀请 =====

    private void requireRooms() {
        if (!data.roomsEnabled) throw new IllegalStateException("管理员已禁用音乐房间");
    }

    private Room getRoom(String id) {
        Room room = data.rooms.get(id);
        if (room == null) throw new IllegalArgumentException("房间 " + id + " 不存在");
        return room;
    }

    private String selectedOwned(ServerPlayer player) {
        requireRooms();
        String id = requireListening(player).selectedRoom;
        if (id == null) throw new IllegalStateException("请先选定要管理的房间");
        if (!getRoom(id).owner.equals(player.getUUID())) throw new IllegalStateException("只有房主可以管理选定的房间");
        return id;
    }

    private Room menuOwnedRoom(ServerPlayer player, String expected) {
        String selected = selectedOwned(player);
        if (!selected.equals(expected)) throw new IllegalStateException("选定房间已更改，请刷新后重试");
        return getRoom(selected);
    }

    private int owned(UUID player) {
        return (int) data.rooms.values().stream().filter(room -> room.owner.equals(player)).count();
    }

    private int joined(UUID player) {
        return (int) data.rooms.values().stream()
                .filter(room -> !room.owner.equals(player) && room.members.contains(player)).count();
    }

    String create(ServerPlayer player, String name) {
        requireRooms();
        requireListening(player);
        UUID actor = player.getUUID();
        if (owned(actor) >= MAX_OWNED) throw new IllegalStateException("每位玩家最多创建 3 个房间");
        Room room = new Room();
        room.name = roomName(name);
        room.owner = actor;
        room.members.add(actor);
        String id = Long.toString(data.nextRoomId++);
        data.rooms.put(id, room);
        changed();
        return "已创建房间 [" + id + "] " + room.name;
    }

    String join(ServerPlayer player, String id) {
        requireRooms();
        requireListening(player);
        Room room = getRoom(id);
        UUID actor = player.getUUID();
        if (room.members.contains(actor)) throw new IllegalStateException("你已加入这个房间");
        if (joined(actor) >= MAX_JOINED) throw new IllegalStateException("每位玩家最多加入 5 个他人的房间");
        room.members.add(actor);
        changed();
        notice(room, player.getScoreboardName() + " 加入了房间 " + room.name, actor);
        return "已加入房间 [" + id + "] " + room.name;
    }

    String select(ServerPlayer player, String id) {
        requireRooms();
        Listener listener = requireListening(player);
        if (id.equals("null")) {
            listener.selectedRoom = null;
            changed();
            return "已取消选定房间";
        }
        Room room = getRoom(id);
        if (!room.members.contains(player.getUUID())) throw new IllegalStateException("请先加入该房间");
        listener.selectedRoom = id;
        changed();
        return "已选定房间 [" + id + "] " + room.name + "。使用 /netmusic scope room 开始收听";
    }

    List<String> rooms(ServerPlayer player) {
        requireRooms();
        Listener listener = requireListening(player);
        List<String> lines = new ArrayList<>(roomsFor(player.getUUID()));
        if (listener.selectedRoom != null) lines.add("选定房间：" + listener.selectedRoom);
        return lines;
    }

    List<String> roomsFor(UUID player) {
        List<String> matches = new ArrayList<>();
        for (var entry : data.rooms.entrySet()) {
            Room room = entry.getValue();
            if (!room.members.contains(player)) continue;
            matches.add("[" + entry.getKey() + "] " + room.name + " · "
                    + (room.owner.equals(player) ? "创建" : "加入"));
        }
        return matches.isEmpty() ? List.of("没有创建或加入任何房间") : matches;
    }

    String inspectRoom(String id) {
        Room room = getRoom(id);
        return "[" + id + "] " + room.name + "，房主：" + playerName(room.owner) + "，成员："
                + String.join("、", room.members.stream().map(this::playerName).toList()) + "，成员权限："
                + permissions(room.permissions, true);
    }

    String rename(ServerPlayer player, String name) {
        Room room = getRoom(selectedOwned(player));
        room.name = roomName(name);
        changed();
        notice(room, "房间已改名为 " + room.name, player.getUUID());
        return "房间已改名为 " + room.name;
    }

    String transfer(ServerPlayer player, UUID recipient) {
        String id = selectedOwned(player);
        Room room = getRoom(id);
        if (!room.members.contains(recipient) || recipient.equals(room.owner)) {
            throw new IllegalArgumentException("只能把房主转给房间内的其他成员");
        }
        if (owned(recipient) >= MAX_OWNED) throw new IllegalStateException("对方的房主名额已满");
        if (joined(room.owner) >= MAX_JOINED) throw new IllegalStateException("你的普通成员名额已满，无法转让");
        withdrawMatching(null, id);
        room.owner = recipient;
        changed();
        notice(room, playerName(recipient) + " 成为了房间 " + room.name + " 的房主", player.getUUID());
        return "已将房主转让给 " + playerName(recipient);
    }

    String kick(ServerPlayer player, UUID recipient) {
        String id = selectedOwned(player);
        Room room = getRoom(id);
        if (recipient.equals(room.owner) || !room.members.remove(recipient)) {
            throw new IllegalArgumentException("只能移出房间内的其他成员");
        }
        Listener listener = data.listeners.get(recipient);
        clearRoom(listener, id, false);
        changed();
        ServerPlayer online = server.getPlayerList().getPlayer(recipient);
        if (online != null && listener != null && listener.enabled) tell(online, "你已被移出房间 " + room.name);
        return "已从房间移出 " + playerName(recipient);
    }

    String deleteOwned(ServerPlayer player) {
        return deleteRoom(selectedOwned(player), false, player.getUUID());
    }

    String deleteRoom(String id, boolean forceServer, UUID actor) {
        Room room = getRoom(id);
        advance();
        for (UUID member : room.members) clearRoom(data.listeners.get(member), id, forceServer);
        data.rooms.remove(id);
        withdrawMatching(null, id);
        changed();
        if (data.enabled) notice(room, "房间 " + room.name + " 已解散", actor);
        return "已解散房间 [" + id + "] " + room.name;
    }

    private static void clearRoom(Listener listener, String id, boolean forceServer) {
        if (listener == null) return;
        if (id.equals(listener.selectedRoom)) listener.selectedRoom = null;
        if (forceServer || id.equals(listener.listeningRoom)) {
            listener.listeningRoom = null;
            listener.scope = Scope.SERVER;
        }
    }

    String invite(ServerPlayer player, UUID target) {
        String id = selectedOwned(player);
        Room room = getRoom(id);
        ServerPlayer recipient = online(target);
        UUID recipientId = recipient.getUUID();
        if (!eligible(recipient)) throw new IllegalStateException("该玩家尚未登录服务器");
        if (!listener(recipient).enabled) throw new IllegalStateException("该玩家已关闭音乐模块");
        if (!ServerPlayNetworking.canSend(recipient, Invite.ID)) throw new IllegalStateException("该玩家未安装音乐客户端");
        if (room.members.contains(recipientId)) throw new IllegalStateException("该玩家已加入该房间");
        if (joined(recipientId) >= MAX_JOINED) throw new IllegalStateException("该玩家已达到加入房间的上限");
        if (invitations.values().stream().anyMatch(i -> i.recipient.equals(recipientId) && i.room.equals(id))) {
            throw new IllegalStateException("已发送邀请，请等待对方回复");
        }
        UUID token = UUID.randomUUID();
        invitations.put(token, new Invitation(id, player.getUUID(), recipientId));
        ServerPlayNetworking.send(recipient, new Invite(token, room.name, player.getScoreboardName(), true));
        return "已向 " + recipient.getScoreboardName() + " 发送房间邀请";
    }

    /** 只接受邀请对象的回复，接受时重新检查房间、限额及房主。 */
    public static void receiveInvite(ServerPlayer player, InviteReply reply) {
        try {
            get(player.level().getServer()).reply(player, reply);
        } catch (IllegalArgumentException | IllegalStateException e) {
            tell(player, e.getMessage());
        }
    }

    private void reply(ServerPlayer player, InviteReply reply) {
        Invitation invite = invitations.get(reply.token());
        if (invite == null || !invite.recipient.equals(player.getUUID())) {
            if (reply.accepted()) throw new IllegalStateException("房间邀请已失效");
            return;
        }
        invitations.remove(reply.token());
        if (!reply.accepted()) return;
        Room room = getRoom(invite.room);
        if (!room.owner.equals(invite.inviter)) {
            throw new IllegalStateException("房间邀请已失效");
        }
        tell(player, join(player, invite.room));
    }

    private void withdrawMatching(UUID player, String room) {
        invitations.keySet().stream().filter(id -> {
            Invitation invite = invitations.get(id);
            return (room != null && room.equals(invite.room))
                    || (player != null && (player.equals(invite.inviter) || player.equals(invite.recipient)));
        }).toList().forEach(this::withdrawInvite);
    }

    private void withdrawInvite(UUID id) {
        Invitation invite = invitations.remove(id);
        ServerPlayer recipient = server.getPlayerList().getPlayer(invite.recipient);
        if (recipient != null && ServerPlayNetworking.canSend(recipient, Invite.ID)) {
            ServerPlayNetworking.send(recipient, new Invite(id, "", "", false));
        }
    }

    String share(ServerPlayer player, UUID target, long id, boolean playlist) {
        requireListening(player);
        ServerPlayer recipient = online(target);
        if (!eligible(recipient)) throw new IllegalStateException("该玩家尚未登录服务器");
        if (!listener(recipient).enabled) throw new IllegalStateException("该玩家已关闭音乐模块");
        String kind = playlist ? "歌单" : "歌曲";
        String add = playlist ? "playlist" : "songid";
        Component message = Component.literal("[网易云音乐] " + player.getScoreboardName() + " 分享了" + kind + " " + id + " ")
                .append(Component.literal("[加入队列]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/netmusic add " + add + " " + id))));
        recipient.sendSystemMessage(message);
        return "已分享" + kind + "给 " + recipient.getScoreboardName();
    }

    private void notice(Room room, String message, UUID except) {
        for (UUID id : room.members) {
            if (id.equals(except)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null && listener(player).enabled && eligible(player)) tell(player, message);
        }
    }

    private static String roomName(String value) {
        String name = value.strip();
        if (name.isBlank() || name.length() > Invite.MAX_ROOM_NAME || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("房间名称须为 1 至 " + Invite.MAX_ROOM_NAME + " 个字符");
        }
        return name;
    }

    UUID playerId(String query) {
        try {
            return UUID.fromString(query);
        } catch (IllegalArgumentException ignored) {
            ServerPlayer player = server.getPlayerList().getPlayerByName(query);
            if (player != null) return player.getUUID();
            return data.listeners.entrySet().stream().filter(entry -> entry.getValue().name.equalsIgnoreCase(query))
                    .map(Map.Entry::getKey).findFirst().orElseThrow(() -> new IllegalArgumentException("找不到玩家 " + query));
        }
    }

    private ServerPlayer online(UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player == null) throw new IllegalArgumentException("该玩家当前不在线");
        return player;
    }

    private String playerName(UUID id) {
        Listener listener = data.listeners.get(id);
        return listener == null || listener.name.isBlank() ? id.toString() : listener.name;
    }

    // ===== 权限配置 =====

    String overview() {
        return "音乐模块：" + (data.enabled ? "已启用" : "已禁用") + "，房间："
                + (data.roomsEnabled ? "已启用" : "已禁用") + "（" + data.rooms.size() + " 个），全服权限："
                + permissions(data.permissions, false);
    }

    private static String permissions(Map<MusicOperation, Boolean> overrides, boolean room) {
        List<String> entries = new ArrayList<>();
        for (MusicOperation op : MusicOperation.values()) {
            entries.add(op.command + "=" + (overrides.getOrDefault(op, room ? op.roomDefault : op.serverDefault)
                    ? "允许" : "拒绝"));
        }
        return String.join("、", entries);
    }

    String roomPermissions(ServerPlayer player) {
        String id = selectedOwned(player);
        return inspectRoom(id);
    }

    String setRoomPermission(ServerPlayer player, MusicOperation op, boolean allowed) {
        Room room = getRoom(selectedOwned(player));
        room.permissions.put(op, allowed);
        changed();
        return "已" + (allowed ? "允许" : "禁止") + "普通成员执行 " + op.command;
    }

    String setPermission(MusicOperation op, boolean allowed) {
        data.permissions.put(op, allowed);
        changed();
        return "已" + (allowed ? "允许" : "禁止") + "全服执行 " + op.command;
    }

    String setEnabled(boolean enabled) {
        advance();
        data.enabled = enabled;
        if (!enabled) {
            List.copyOf(invitations.keySet()).forEach(this::withdrawInvite);
            batches.clear();
        }
        changed();
        return enabled ? "已启用音乐模块" : "已禁用音乐模块";
    }

    String setRoomsEnabled(boolean enabled) {
        advance();
        data.roomsEnabled = enabled;
        if (!enabled) {
            for (Listener listener : data.listeners.values()) {
                if (listener.scope == Scope.ROOM) {
                    listener.scope = Scope.SERVER;
                    listener.listeningRoom = null;
                }
            }
            List.copyOf(invitations.keySet()).forEach(this::withdrawInvite);
        }
        changed();
        return enabled ? "已启用音乐房间" : "已禁用音乐房间";
    }

    private static void tell(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.literal("[网易云音乐] " + message));
    }
}
