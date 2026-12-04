package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.MenuIcon;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.netmusic.MusicOperation;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerRequest;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerRow;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Reply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Request;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.View;

/** Shift+F 音乐页。共享操作由服务端确认，账户和密钥操作留在本机。 */
@SuppressWarnings("null")
public final class MusicMenuScreen extends Screen implements YzuiMenuScreen {
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_STEP = 23;
    private static int sequence;

    private enum Page {
        PLAY("播放"), SEARCH("搜索"), ROOMS("房间"), ACCOUNT("账户"), ADMIN("管理"),
        QUEUE("待播队列"), HISTORY("播放历史"), FAVORITES("我喜欢的音乐"),
        ROOM_MANAGE("房主管理"), ROOM_RULES("成员权限"), SERVER_RULES("全服权限"), DETAILS("查询结果");

        final String label;

        Page(String label) { this.label = label; }

        Page tab() {
            return switch (this) {
                case QUEUE, HISTORY -> PLAY;
                case ROOM_MANAGE, ROOM_RULES -> ROOMS;
                case FAVORITES -> ACCOUNT;
                case SERVER_RULES, DETAILS -> ADMIN;
                default -> this;
            };
        }
    }

    private record Button(String label, Runnable action, boolean active) {}
    private record Row(String label, List<Button> actions) {}
    private record Label(Component text, int y) {}

    private final Screen parent;
    private final List<Label> labels = new ArrayList<>();
    private Page page = Page.PLAY;
    private View view;
    private int pending;
    private int detailRequest;
    private boolean observedPlaying;
    private int networkTicks;
    private int listPage;
    private int pageCount = 1;
    private int playY = -1;
    private int detailY;
    private List<FormattedCharSequence> detailLines = List.of();
    private String details = "";
    private String feedback = "";
    private boolean error;
    private String searchDraft = "";
    private List<MusicTrack> searchResults = List.of();
    private List<MusicTrack> favoriteResults = List.of();
    private int favoritePage = 1;
    private int favoriteFirst = 1;
    private boolean favoriteMore;
    private int externalRequest;

    public MusicMenuScreen(Screen parent) {
        super(Component.translatable("screen.youzaiworldcore.navigation.music"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        rebuild();
        if (pending == 0 && ClientPlayNetworking.canSend(Request.ID)) send(Action.VIEW, "", "");
    }

    @Override
    public void tick() {
        var state = NetMusicClient.state();
        if (page == Page.PLAY && observedPlaying != (state != null && state.playing())) rebuild();
        if (++networkTicks >= (pending == 0 ? 60 : 120) && ClientPlayNetworking.canSend(Request.ID)) {
            send(Action.VIEW, "", "");
        }
    }

    void reply(Reply reply) {
        if (reply.requestId() != 0 && pending != reply.requestId()) return;
        if (reply.requestId() != 0) pending = 0;
        boolean changed = !reply.view().equals(view);
        view = reply.view();
        if (!reply.message().isEmpty()) feedback(reply.message(), reply.failed());
        if (page == Page.DETAILS && reply.requestId() > 0 && reply.requestId() == detailRequest) {
            details = reply.message();
            listPage = 0;
            changed = true;
        }
        if (changed) {
            if (!view.administrator() && page.tab() == Page.ADMIN) page = Page.PLAY;
            if (!ownsSelected() && (page == Page.ROOM_MANAGE || page == Page.ROOM_RULES)) page = Page.ROOMS;
            rebuild();
        }
    }

    void feedback(String text, boolean failed) {
        feedback = text;
        error = failed;
    }

    private void send(Action action, String first, String second) {
        String context = view == null ? "" : switch (action) {
            case INVITE, RENAME, KICK, TRANSFER, DELETE_OWNED, ROOM_PERMISSION -> view.selected();
            default -> view.target();
        };
        send(action, context, first, second);
    }

    private void send(Action action, String context, String first, String second) {
        if (!ClientPlayNetworking.canSend(Request.ID)) {
            feedback("当前服务器不支持音乐菜单", true);
            return;
        }
        if (first.length() > 256 || second.length() > 64) {
            feedback("输入内容过长", true);
            return;
        }
        pending = nextRequestId();
        networkTicks = 0;
        ClientPlayNetworking.send(new Request(pending, action, context, first, second));
    }

    static int nextRequestId() {
        if (sequence == Integer.MAX_VALUE) sequence = 0;
        return ++sequence;
    }

    private void go(Page next) {
        page = next;
        listPage = 0;
        rebuild();
    }

    @Override
    public void onClose() {
        switch (page) {
            case QUEUE, HISTORY -> go(Page.PLAY);
            case FAVORITES -> go(Page.ACCOUNT);
            case ROOM_MANAGE -> go(Page.ROOMS);
            case ROOM_RULES -> go(Page.ROOM_MANAGE);
            case SERVER_RULES, DETAILS -> go(Page.ADMIN);
            default -> GuiAnimationController.setScreenImmediately(minecraft.gui, parent);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    private int panelWidth() { return Math.min(600, width - 16); }
    private int panelHeight() { return Math.min(418, height - 8); }
    private int left() { return (width - panelWidth()) / 2 + 12; }
    private int top() { return (height - panelHeight()) / 2; }
    private int inside() { return panelWidth() - 24; }
    private int body() { return top() + 50; }
    private int footer() { return top() + panelHeight() - 34; }

    private boolean listening() { return view != null && view.listening(); }
    private boolean permits(MusicOperation operation) { return view != null && view.permits(operation); }
    private boolean roomAvailable() { return listening() && view.roomsEnabled(); }
    private boolean hasRoom() { return roomAvailable() && !view.selected().isEmpty(); }
    private boolean ownsSelected() {
        return hasRoom() && view.rooms().stream().anyMatch(room -> room.id().equals(view.selected()) && room.owned());
    }

    private void rebuild() {
        clearWidgets();
        labels.clear();
        playY = -1;
        detailLines = List.of();
        pageCount = 1;
        int x = left();
        addRenderableWidget(new TransparentButton(x, top() + 3, 24, 22,
                Component.translatable("gui.back"), this::onClose).setLineIcon(MenuIcon.CHEVRON_LEFT)
                .setStyle(YzuiTheme.ButtonStyle.TEXT));
        addRenderableWidget(new MenuCloseButton(x + inside() - 28, top() + 1, this));
        List<Page> tabs = view != null && view.administrator()
                ? List.of(Page.PLAY, Page.SEARCH, Page.ROOMS, Page.ACCOUNT, Page.ADMIN)
                : List.of(Page.PLAY, Page.SEARCH, Page.ROOMS, Page.ACCOUNT);
        int tabWidth = (inside() - (tabs.size() - 1) * 4) / tabs.size();
        for (int i = 0; i < tabs.size(); i++) {
            Page tab = tabs.get(i);
            var button = place(tab.label, () -> go(tab), true, x + i * (tabWidth + 4), top() + 26, tabWidth);
            button.setStyle(page.tab() == tab ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT);
        }
        switch (page) {
            case PLAY -> play();
            case QUEUE -> queue(false);
            case HISTORY -> queue(true);
            case SEARCH -> searchPage();
            case FAVORITES -> favoritesPage();
            case ROOMS -> rooms();
            case ROOM_MANAGE -> manageRoom();
            case ROOM_RULES -> rules(true);
            case ACCOUNT -> account();
            case ADMIN -> administration();
            case SERVER_RULES -> rules(false);
            case DETAILS -> showDetails();
        }
    }

    private void play() {
        playY = body();
        boolean compact = panelHeight() < 172;
        int step = compact ? 21 : ROW_STEP;
        int y = body() + (compact ? 33 : 39);
        buttons(y, btn("全服", Action.SERVER, listening()), btn("房间", Action.ROOM, hasRoom()),
                btn("个人", Action.PERSON, listening()),
                btn(listening() ? "停止收听" : "开启收听", listening() ? Action.OFF : Action.ON,
                        view != null && view.enabled()));
        var state = NetMusicClient.state();
        boolean playing = observedPlaying = state != null && state.playing();
        y += step;
        buttons(y, btn(playing ? "暂停" : "播放", playing ? Action.PAUSE : Action.PLAY,
                        listening() && permits(playing ? MusicOperation.PAUSE : MusicOperation.PLAY)),
                btn("下一首", Action.NEXT, permits(MusicOperation.NEXT)),
                button("跳转", this::seek, permits(MusicOperation.PROGRESS)),
                button("音量 " + NetMusicClientConfig.volume() + "%", this::volume, listening()));
        buttons(y + step, button("待播队列", () -> go(Page.QUEUE), listening()),
                button("播放历史", () -> go(Page.HISTORY), permits(MusicOperation.LIST)),
                button("分享单曲", () -> share(0, false), listening()));
    }

    private void queue(boolean history) {
        int y = body();
        if (!history) {
            boolean removable = permits(MusicOperation.REMOVE);
            buttons(y, button("按歌曲 ID 移除", () -> input("移除歌曲",
                            values -> send(Action.REMOVE_SONG, values.getFirst(), ""), "歌曲 ID"), removable),
                    button("按序号区间移除", () -> input("移除待播区间",
                            values -> send(Action.REMOVE_RANGE, values.get(0), values.get(1)), "起始序号", "终止序号"), removable),
                    button("清空队列", () -> confirm("移除可由你操作的待播歌曲？",
                            () -> send(Action.REMOVE_ALL, "", "")), removable));
            y += ROW_STEP;
        }
        if (view == null || !permits(MusicOperation.LIST)) {
            label(y, "当前收听范围不允许查看列表");
            return;
        }
        List<Row> rows = new ArrayList<>();
        if (history) {
            for (MusicTrack song : view.history()) rows.add(songRow(song, ""));
        } else {
            for (int i = 0; i < view.queue().size(); i++) {
                var row = view.queue().get(i);
                int at = i + 1;
                MusicTrack song = row.track();
                rows.add(new Row(at + " · " + song.description(), List.of(
                        button("分享", () -> share(song.id(), false), listening()),
                        button("移除", () -> send(Action.REMOVE_NUMBER, Integer.toString(at), Long.toString(song.id())),
                                row.removable()))));
            }
        }
        listing(y, rows, history ? "暂无播放历史" : "待播队列为空");
    }

    private void searchPage() {
        int y = body();
        EditBox query = new EditBox(font, left(), y, inside() - 57, ROW_HEIGHT, Component.literal("关键词"));
        query.setHint(Component.literal("搜索歌曲、歌手或专辑"));
        query.setMaxLength(128);
        query.setValue(searchDraft);
        query.setResponder(value -> searchDraft = value);
        query.active = listening();
        addRenderableWidget(query);
        place("搜索", this::search, listening(), left() + inside() - 51, y, 51);
        buttons(y + ROW_STEP, button("添加单曲 ID", this::addSongById, permits(MusicOperation.ADD)),
                button("添加歌单", this::addPlaylist, permits(MusicOperation.ADD)),
                button("分享歌单", () -> share(0, true), listening()));
        listing(y + ROW_STEP * 2, searchResults.stream().map(song -> songRow(song, "")).toList(),
                "输入关键词查找歌曲");
    }

    private void rooms() {
        int y = body();
        String selection = hasRoom() ? "选定房间 #" + view.selected() : "尚未选定房间";
        label(y, view != null && !view.roomsEnabled() ? "管理员已关闭房间功能" : selection);
        buttons(y + 13, button("创建", () -> input("创建房间",
                        values -> send(Action.CREATE, values.getFirst(), ""), "房间名称"), roomAvailable()),
                button("加入", () -> input("加入房间",
                        values -> send(Action.JOIN, values.getFirst(), ""), "房间 ID"), roomAvailable()),
                btn("开始收听", Action.ROOM, hasRoom()), btn("清除选定", Action.SELECT, hasRoom()),
                button("房主管理", () -> go(Page.ROOM_MANAGE), ownsSelected()));
        var rows = view == null ? List.<Row>of() : view.rooms().stream().map(room -> new Row(
                "#" + room.id() + "  " + room.name() + (room.owned() ? " · 房主" : " · 成员"),
                List.of(button(room.id().equals(view.selected()) ? "已选定" : "选定",
                        () -> send(Action.SELECT, room.id(), ""),
                        roomAvailable() && !room.id().equals(view.selected()))))).toList();
        listing(y + 13 + ROW_STEP, rows, "你还没有创建或加入房间");
    }

    private void manageRoom() {
        int y = body();
        if (!ownsSelected()) {
            label(y, "请先选定你管理的房间");
            return;
        }
        buttons(y, button("邀请", () -> roomPlayer("邀请在线玩家", Action.INVITE), true),
                button("改名", () -> input("重命名房间",
                        values -> send(Action.RENAME, values.getFirst(), ""), "新名称"), true),
                button("成员权限", () -> go(Page.ROOM_RULES), true),
                button("解散", () -> confirm("解散选定的音乐房间？",
                        () -> send(Action.DELETE_OWNED, "", "")), true));
        buttons(y + ROW_STEP, button("移出成员", () -> roomPlayer("移出成员", Action.KICK), true),
                button("转让房主", () -> roomPlayer("转让房主", Action.TRANSFER), true));
        List<Row> rows = view.members().stream().map(name -> new Row(name, List.of())).toList();
        label(y + ROW_STEP * 2, "房间 #" + view.selected() + " · " + view.memberCount() + " 位成员");
        listing(y + ROW_STEP * 2 + 13, rows, "暂无成员");
    }

    private void roomPlayer(String title, Action action) {
        String room = view.selected();
        choosePlayer(title, action, room, player -> {
            Runnable apply = () -> send(action, room, player.id().toString(), "");
            if (action == Action.INVITE) apply.run();
            else confirm(title + " " + player.name() + "？", apply);
        });
    }

    private void account() {
        int y = body();
        boolean cookie = !NetMusicClientConfig.cookie().isEmpty();
        boolean key = !NetMusicClientConfig.key().isEmpty();
        label(y, cookie ? "网易云 · 已保存登录凭据" : "网易云 · 未登录");
        buttons(y + 13, button("扫码登录", () -> NetMusicClient.login(minecraft), listening() && !cookie),
                button("查询账号", this::accountStatus, listening() && cookie),
                button("登出", () -> confirm("登出网易云并清除本机登录凭据？",
                        () -> {
                            NetMusicClient.logout(minecraft);
                            rebuild();
                        }), listening() && cookie),
                button("我喜欢的音乐", () -> loadFavorites(1), listening() && cookie));
        y += 44;
        label(y, key ? "ChKSz · 本机已配置密钥" : "ChKSz · 未配置密钥");
        buttons(y + 13, button("设置密钥", this::configureKey, listening()),
                button("清除密钥", () -> confirm("删除本机 ChKSz API 密钥？", () -> {
                    NetMusicClientConfig.setKey("");
                    feedback("已清除本机密钥", false);
                    rebuild();
                }), listening() && key),
                button("最近额度", () -> feedback(ChkszMusicApi.status(), false), listening()));
    }

    private void favoritesPage() {
        int y = body();
        buttons(y, button("上一组", () -> loadFavorites(favoritePage - 1), listening() && favoritePage > 1),
                button("下一组", () -> loadFavorites(favoritePage + 1), listening() && favoriteMore));
        label(y + ROW_STEP, "我喜欢的音乐 · 第 " + favoritePage + " 组");
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < favoriteResults.size(); i++) {
            rows.add(songRow(favoriteResults.get(i), (favoriteFirst + i) + " · "));
        }
        listing(y + ROW_STEP + 13, rows, "这一组没有歌曲");
    }

    private void administration() {
        if (view == null || !view.administrator()) return;
        int y = body();
        buttons(y, button(view.enabled() ? "禁用音乐模块" : "启用音乐模块", () ->
                        confirm(view.enabled() ? "禁用全服音乐模块？" : "启用全服音乐模块？",
                                () -> send(Action.ADMIN_ENABLE, Boolean.toString(!view.enabled()), "")), true),
                button(view.roomsEnabled() ? "禁用房间" : "启用房间", () -> send(Action.ADMIN_ROOMS,
                        Boolean.toString(!view.roomsEnabled()), ""), true),
                button("全服权限", () -> go(Page.SERVER_RULES), true));
        buttons(y + ROW_STEP, button("查询房间", () -> input("查询音乐房间",
                        values -> lookup(Action.ADMIN_ROOM, values.getFirst()), "房间 ID"), true),
                button("查询玩家房间", () -> choosePlayer("查询玩家房间", Action.ADMIN_PLAYER, "",
                        player -> lookup(Action.ADMIN_PLAYER, player.id().toString())), true),
                button("解散房间", () -> input("管理员解散房间", values -> {
                    String id = values.getFirst();
                    confirm("解散房间 #" + id + " 并将相关玩家切回全服？",
                            () -> send(Action.ADMIN_DELETE, id, ""));
                }, "房间 ID"), true));
    }

    private void lookup(Action action, String target) {
        details = "";
        go(Page.DETAILS);
        send(action, target, "");
        detailRequest = pending;
    }

    private void rules(boolean room) {
        if (view == null || (room ? !ownsSelected() : !view.administrator())) return;
        int mask = room ? view.roomRules() : view.serverRules();
        List<Row> rows = new ArrayList<>();
        for (MusicOperation operation : MusicOperation.values()) {
            boolean allowed = View.allows(mask, operation);
            String status = allowed ? "允许" : "拒绝";
            rows.add(new Row(operationLabel(operation) + " · " + status, List.of(button(
                    allowed ? "改为拒绝" : "改为允许",
                    () -> send(room ? Action.ROOM_PERMISSION : Action.ADMIN_PERMISSION,
                            operation.name(), Boolean.toString(!allowed)), true))));
        }
        listing(body(), rows, "");
    }

    private static String operationLabel(MusicOperation operation) {
        return switch (operation) {
            case PLAY -> "播放";
            case PAUSE -> "暂停";
            case NEXT -> "下一首";
            case PROGRESS -> "跳转进度";
            case ADD -> "加歌";
            case REMOVE -> "移除歌曲";
            case LIST -> "查看列表";
        };
    }

    private void showDetails() {
        if (details.isBlank()) {
            label(body(), "正在查询…");
            return;
        }
        detailLines = font.split(Component.literal(details), inside() - 6);
        detailY = body();
        pageCount = Math.max(1, (detailLines.size() + detailPageSize() - 1) / detailPageSize());
        pageControls();
    }

    private int detailPageSize() {
        return Math.max(1, (footer() - detailY - 4) / 12);
    }

    private void search() {
        String query = searchDraft.strip();
        if (query.isEmpty()) {
            feedback("请输入搜索关键词", true);
            return;
        }
        int request = ++externalRequest;
        feedback("正在搜索…", false);
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.search(query, cookie), (tracks, issue) -> {
            if (request != externalRequest || minecraft.gui.screen() != this) return;
            searchResults = tracks == null ? List.of() : tracks;
            feedback(issue != null ? issue : "找到 " + searchResults.size() + " 首歌曲", issue != null);
            if (page == Page.SEARCH) {
                listPage = 0;
                rebuild();
            }
        });
    }

    private void loadFavorites(int sourcePage) {
        String cookie = NetMusicClientConfig.cookie();
        if (cookie.isEmpty()) {
            feedback("请先登录网易云", true);
            return;
        }
        int request = ++externalRequest;
        feedback("正在读取我喜欢的音乐…", false);
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.favorites(sourcePage, cookie), (result, issue) -> {
            if (request != externalRequest || minecraft.gui.screen() != this
                    || !cookie.equals(NetMusicClientConfig.cookie())) return;
            if (issue != null || result == null) {
                feedback(issue == null ? "无法读取我喜欢的音乐" : issue, true);
                return;
            }
            favoriteResults = result.tracks();
            favoriteMore = result.more();
            favoriteFirst = result.firstIndex();
            favoritePage = sourcePage;
            feedback("", false);
            go(Page.FAVORITES);
        });
    }

    private void accountStatus() {
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.account(cookie), (result, issue) -> {
            if (minecraft.gui.screen() != this || !cookie.equals(NetMusicClientConfig.cookie())) return;
            if (issue != null) feedback(issue, true);
            else if (result == null) feedback("登录已失效，请登出后重新扫码", true);
            else feedback("已登录 " + result.name() + "（" + result.id() + "）", false);
        });
    }

    private Row songRow(MusicTrack song, String prefix) {
        return new Row(prefix + song.description(), List.of(
                button("加入队列", () -> add(() -> List.of(song)), permits(MusicOperation.ADD)),
                button("分享", () -> share(song.id(), false), listening())));
    }

    private void add(NetMusicClient.Work<List<MusicTrack>> work) {
        feedback("正在添加歌曲…", false);
        NetMusicClient.add(minecraft, work);
    }

    private void addSongById() {
        input("添加单曲", values -> {
            long id = positive(values.getFirst());
            String cookie = NetMusicClientConfig.cookie();
            add(() -> List.of(NeteaseMusicApi.song(id, cookie)));
        }, "歌曲 ID");
    }

    private void addPlaylist() {
        input("添加歌单", values -> {
            long id = positive(values.get(0));
            boolean whole = values.get(1).isBlank() && values.get(2).isBlank();
            int first = whole ? 1 : Math.toIntExact(positive(values.get(1)));
            int last = whole ? Integer.MAX_VALUE : Math.toIntExact(positive(values.get(2)));
            if (last < first) throw new IllegalArgumentException("终止序号不能小于起始序号");
            String cookie = NetMusicClientConfig.cookie();
            add(() -> NeteaseMusicApi.playlist(id, first - 1, last, cookie));
        }, "歌单 ID", "起始序号（整张留空）", "终止序号（整张留空）");
    }

    private void seek() {
        open(new MusicMenuForm(this, "跳转播放进度", false, List.of("秒数或分:秒"),
                List.of(new MusicMenuForm.Submit("从开头", values -> send(Action.SEEK_BEGIN, values.getFirst(), "")),
                        new MusicMenuForm.Submit("距结尾", values -> send(Action.SEEK_END, values.getFirst(), "")))));
    }

    private void volume() {
        input("设置音乐音量", values -> {
            int percentage = Integer.parseInt(values.getFirst());
            if (percentage < 0 || percentage > 100) throw new IllegalArgumentException("音量须为 0 到 100");
            NetMusicClientConfig.setVolume(percentage);
            feedback("音量已设为 " + percentage + "%", false);
            rebuild();
        }, "音量百分比（0–100）");
    }

    private void configureKey() {
        open(new MusicMenuForm(this, "设置本机 ChKSz 密钥", true, List.of("API 密钥"),
                List.of(new MusicMenuForm.Submit("保存到本机", values -> {
                    String key = values.getFirst();
                    if (!ChkszMusicApi.validKey(key)) throw new IllegalArgumentException("密钥应以 chksz_ 开头");
                    NetMusicClientConfig.setKey(key);
                    feedback("已将密钥保存到本机", false);
                    rebuild();
                }))));
    }

    private void share(long id, boolean playlist) {
        Action action = playlist ? Action.SHARE_PLAYLIST : Action.SHARE_SONG;
        String title = playlist ? "分享歌单" : "分享歌曲";
        if (id > 0) {
            shareWith(title, action, id);
        } else {
            input(title, values -> shareWith(title, action, positive(values.getFirst())), playlist ? "歌单 ID" : "歌曲 ID");
        }
    }

    private void shareWith(String title, Action action, long id) {
        choosePlayer(title, action, "", player -> send(action, Long.toString(id), player.id().toString()));
    }

    private void choosePlayer(String title, Action action, String room, Consumer<PlayerRow> select) {
        if (!ClientPlayNetworking.canSend(PlayerPickerRequest.ID)) {
            feedback("当前服务器不支持音乐玩家选择器", true);
            return;
        }
        open(new MusicPlayerPickerScreen(this, title, action, room, select));
    }

    private static long positive(String value) {
        long id = Long.parseLong(value);
        if (id <= 0) throw new IllegalArgumentException("请输入正整数 ID 或序号");
        return id;
    }

    private void input(String title, Consumer<List<String>> apply, String... fields) {
        open(new MusicMenuForm(this, title, false, List.of(fields), List.of(new MusicMenuForm.Submit("确定", apply))));
    }

    private void confirm(String question, Runnable accept) {
        open(new ConfirmScreen(answer -> {
            open(this);
            if (answer) accept.run();
        }, Component.literal(question), Component.empty(),
                Component.translatable("gui.yes"), Component.translatable("gui.cancel")) {
            @Override public void onClose() { open(MusicMenuScreen.this); }
            @Override public boolean isPauseScreen() { return false; }
        });
    }

    void open(Screen screen) {
        GuiAnimationController.setScreenImmediately(minecraft.gui, screen);
    }

    private void label(int y, String content) { labels.add(new Label(Component.literal(content), y)); }

    private Button btn(String title, Action action, boolean active) {
        return button(title, () -> send(action, "", ""), active);
    }

    private static Button button(String title, Runnable action, boolean active) { return new Button(title, action, active); }

    private void buttons(int y, Button... buttons) {
        int buttonWidth = (inside() - (buttons.length - 1) * 4) / buttons.length;
        for (int i = 0; i < buttons.length; i++) {
            Button button = buttons[i];
            place(button.label, button.action, button.active, left() + i * (buttonWidth + 4), y, buttonWidth);
        }
    }

    private TransparentButton place(String label, Runnable action, boolean active, int x, int y, int w) {
        Component text = Component.literal(label);
        var button = new TransparentButton(x, y, w, ROW_HEIGHT, text, action);
        button.setTooltip(Tooltip.create(text));
        button.active = active;
        return addRenderableWidget(button);
    }

    private void listing(int y, List<Row> rows, String empty) {
        if (rows.isEmpty()) {
            label(y + 2, empty);
            return;
        }
        int count = Math.max(1, (footer() - y - 2) / ROW_STEP);
        pageCount = (rows.size() + count - 1) / count;
        listPage = Math.clamp(listPage, 0, pageCount - 1);
        int first = listPage * count;
        for (int i = first; i < Math.min(first + count, rows.size()); i++) {
            Row row = rows.get(i);
            int at = y + (i - first) * ROW_STEP;
            int used = 0;
            for (int j = row.actions.size() - 1; j >= 0; j--) {
                Button button = row.actions.get(j);
                int buttonWidth = Math.min(76, font.width(button.label) + 16);
                used += buttonWidth + 4;
                place(button.label, button.action, button.active, left() + inside() - used + 4, at, buttonWidth);
            }
            var text = place(row.label, () -> {}, false, left(), at, inside() - used);
            text.setStyle(YzuiTheme.ButtonStyle.TEXT);
            text.setTextLeftAligned(true);
        }
        pageControls();
    }

    private void pageControls() {
        if (pageCount <= 1) return;
        listPage = Math.clamp(listPage, 0, pageCount - 1);
        place("上一页", () -> { listPage--; rebuild(); }, listPage > 0, left(), footer(), 54);
        place("下一页", () -> { listPage++; rebuild(); }, listPage + 1 < pageCount,
                left() + inside() - 54, footer(), 54);
    }

    @Override
    public boolean keyPressed(KeyEvent key) {
        if (key.isEscape()) {
            onClose();
            return true;
        }
        if (page == Page.SEARCH && (key.key() == InputConstants.KEY_RETURN || key.key() == InputConstants.KEY_NUMPADENTER)
                && getFocused() instanceof EditBox && listening()) {
            search();
            return true;
        }
        return super.keyPressed(key);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        YzuiMenuPanel.card(graphics, left() - 12, top(), panelWidth(), panelHeight());
        String screenTitle = page == page.tab() ? title.getString() : title.getString() + " · " + page.label;
        YzuiTheme.label(graphics, font, Component.literal(screenTitle), left() + 29, top() + 10,
                inside() - 62, YzuiTheme.text(), false);
        for (Label label : labels) {
            YzuiTheme.label(graphics, font, label.text, left() + 3, label.y, inside() - 6, YzuiTheme.textMuted(), false);
        }
        if (playY >= 0) renderPlayer(graphics);
        for (int i = 0; i < detailPageSize() && listPage * detailPageSize() + i < detailLines.size(); i++) {
            graphics.text(font, detailLines.get(listPage * detailPageSize() + i), left() + 3,
                    detailY + i * 12, YzuiTheme.text(), false);
        }
        if (pageCount > 1) {
            YzuiTheme.label(graphics, font, Component.literal((listPage + 1) + " / " + pageCount),
                    left() + 55, footer() + 6, inside() - 110, YzuiTheme.textMuted(), true);
        }
        String note = feedback;
        if (note.isBlank() && view == null) note = ClientPlayNetworking.canSend(Request.ID)
                ? "正在读取音乐状态…" : "当前服务器不支持音乐菜单";
        if (!note.isBlank()) {
            YzuiTheme.label(graphics, font, Component.literal(note.replace('\n', ' ')), left() + 3,
                    footer() + 22, inside() - 6, error ? YzuiTheme.warning() : YzuiTheme.textMuted(), false);
            if ((note.indexOf('\n') >= 0 || font.width(note) > inside() - 6) && mouseX >= left() && mouseX < left() + inside()
                    && mouseY >= footer() + 20 && mouseY <= footer() + 33) {
                graphics.setTooltipForNextFrame(font, Component.literal(note), mouseX, mouseY);
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void renderPlayer(GuiGraphicsExtractor graphics) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        String headline = track == null ? "暂无正在播放的歌曲" : track.name() + " · " + track.artists();
        long position = track == null ? 0 : NetMusicClient.displayPosition();
        String target = state != null ? state.target() : view == null ? "" : view.target();
        String scope = target.startsWith("room:") ? "房间 #" + target.substring(5)
                : target.equals("person") ? "个人收听" : "全服收听";
        String status = !listening() ? "未开启" : track == null ? "空闲" : state.playing() ? "播放中" : "已暂停";
        String timing = track == null ? "" : " · " + MusicTrack.formatTime(position) + " / " + MusicTrack.formatTime(track.durationMs());
        YzuiTheme.label(graphics, font, Component.literal(headline), left() + 3, playY, inside() - 6, YzuiTheme.text(), false);
        YzuiTheme.label(graphics, font, Component.literal(scope + " · " + status + timing), left() + 3, playY + 14,
                inside() - 6, YzuiTheme.textMuted(), false);
        int start = left() + 3;
        int extent = inside() - 6;
        graphics.fill(start, playY + 29, start + extent, playY + 32, YzuiTheme.alpha(YzuiTheme.textMuted(), 0.24f));
        if (track != null) {
            int progress = (int) (extent * Math.clamp((double) position / track.durationMs(), 0, 1));
            if (progress > 0) graphics.fill(start, playY + 29, start + progress, playY + 32, YzuiTheme.primary());
        }
    }
}
