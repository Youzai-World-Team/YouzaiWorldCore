package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.MenuIcon;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuControls.Icon;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuControls.IconButton;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuControls.Slider;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuControls.NavigationButton;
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
        LYRICS("歌词"), SCOPE("收听范围"), ROOM_MANAGE("房主管理"), ROOM_RULES("成员权限"), SERVER_RULES("全服权限"), DETAILS("查询结果");

        final String label;

        Page(String label) { this.label = label; }

        Page tab() {
            return switch (this) {
                case QUEUE, HISTORY, LYRICS, SCOPE -> PLAY;
                case ROOM_MANAGE, ROOM_RULES -> ROOMS;
                case FAVORITES -> ACCOUNT;
                case SERVER_RULES, DETAILS -> ADMIN;
                default -> this;
            };
        }
    }

    private record Button(String label, Runnable action, boolean active) {}
    private record Row(String label, List<Button> actions, MusicTrack track, String number) {
        Row(String label, List<Button> actions) { this(label, actions, null, ""); }
    }
    private record PaintedRow(Row row, int y, int textWidth) {}
    private record Empty(int y, String title, String hint) {}
    private record Label(Component text, int y) {}

    private final Screen parent;
    private final List<Label> labels = new ArrayList<>();
    private final List<PaintedRow> paintedRows = new ArrayList<>();
    private final LyricMotion lyricMotion = new LyricMotion();
    private MusicMenuLayout layout;
    private Empty empty;
    private EditBox searchBox;
    private Slider progressSlider;
    private Slider volumeSlider;
    private int listOffset;
    private int visibleRows;
    private int rowTotal;
    private int rowAreaBottom;
    private int listY;
    private int heroHeight;
    private boolean tableHeader;
    private boolean searchBusy;
    private boolean favoriteBusy;
    private boolean searched;
    private long observedTrack;
    private String observedTarget = "";
    private String observedCookie = "";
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
    private int searchRequest;
    private int favoriteRequest;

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
        long track = state == null || state.track() == null ? 0 : state.track().id();
        boolean playing = state != null && state.playing();
        String target = state == null ? "" : state.target();
        if (observedPlaying != playing || observedTrack != track || !observedTarget.equals(target)
                || !observedCookie.equals(NetMusicClientConfig.cookie())) rebuild();
        if (pending != 0 && ++networkTicks >= 100) {
            pending = 0;
            feedback("音乐操作响应超时，请重试", true);
        } else if (pending == 0 && ++networkTicks >= 60 && ClientPlayNetworking.canSend(Request.ID)) {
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
        listOffset = 0;
        rebuild();
    }

    @Override
    public void onClose() {
        switch (page) {
            case QUEUE, HISTORY, LYRICS, SCOPE -> go(Page.PLAY);
            case FAVORITES -> go(Page.ACCOUNT);
            case ROOM_MANAGE -> go(Page.ROOMS);
            case ROOM_RULES -> go(Page.ROOM_MANAGE);
            case SERVER_RULES, DETAILS -> go(Page.ADMIN);
            default -> GuiAnimationController.setScreenImmediately(minecraft.gui, parent);
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    private int panelWidth() { return layout.width(); }
    private int panelHeight() { return layout.height(); }
    private int left() { return layout.contentX(); }
    private int top() { return layout.y(); }
    private int inside() { return layout.contentWidth(); }
    private int body() { return layout.bodyY(); }
    private int footer() { return layout.footerY(); }

    private boolean listening() { return view != null && view.listening(); }
    private boolean permits(MusicOperation operation) { return view != null && view.permits(operation); }
    private boolean roomAvailable() { return listening() && view.roomsEnabled(); }
    private boolean hasRoom() { return roomAvailable() && !view.selected().isEmpty(); }
    private boolean ownsSelected() {
        return hasRoom() && view.rooms().stream().anyMatch(room -> room.id().equals(view.selected()) && room.owned());
    }

    private void rebuild() {
        boolean searchFocused = searchBox != null && getFocused() == searchBox;
        int searchCursor = searchBox == null ? 0 : searchBox.getCursorPosition();
        layout = MusicMenuLayout.fit(width, height);
        clearWidgets();
        labels.clear();
        paintedRows.clear();
        empty = null;
        searchBox = null;
        progressSlider = null;
        volumeSlider = null;
        playY = -1;
        tableHeader = false;
        rowTotal = 0;
        detailLines = List.of();
        pageCount = 1;
        var state = NetMusicClient.state();
        observedPlaying = state != null && state.playing();
        observedTrack = state == null || state.track() == null ? 0 : state.track().id();
        observedTarget = state == null ? "" : state.target();
        observedCookie = NetMusicClientConfig.cookie();
        navigation();
        header();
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
            case LYRICS -> lyricsPage();
            case SCOPE -> scopePage();
        }
        playerControls();
        if (searchFocused && searchBox != null) { setFocused(searchBox); searchBox.setCursorPosition(searchCursor); }
    }

    private void navigation() {
        List<Page> pages = new ArrayList<>(List.of(Page.PLAY, Page.SEARCH, Page.QUEUE, Page.HISTORY,
                Page.FAVORITES, Page.ROOMS, Page.LYRICS, Page.ACCOUNT));
        if (view != null && view.administrator()) pages.add(Page.ADMIN);
        for (int i = 0; i < pages.size(); i++) {
            Page destination = pages.get(i);
            Runnable visit = () -> {
                if (destination == Page.FAVORITES) {
                    if (NetMusicClientConfig.cookie().isEmpty()) {
                        go(Page.ACCOUNT);
                        feedback("登录网易云后即可查看我喜欢的音乐", false);
                    } else {
                        go(Page.FAVORITES);
                        if (favoriteResults.isEmpty()) loadFavorites(1);
                    }
                } else go(destination);
            };
            int size = layout.horizontal() ? (inside() - (pages.size() - 1) * 3) / pages.size() : 26;
            int x = layout.horizontal() ? left() + i * (size + 3) : layout.x() + 8;
            int y = layout.horizontal() ? top() + 29 : top() + 43 + i * 24;
            boolean selected = destination == page || (destination == Page.ROOMS && page.tab() == Page.ROOMS)
                    || (destination == Page.ADMIN && page.tab() == Page.ADMIN);
            var style = selected ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT;
            Icon icon = switch (destination) {
                case PLAY -> Icon.NOTE;
                case SEARCH -> Icon.SEARCH;
                case QUEUE -> Icon.QUEUE;
                case HISTORY -> Icon.HISTORY;
                case FAVORITES -> Icon.HEART;
                case LYRICS -> Icon.LYRICS;
                default -> null;
            };
            if (layout.horizontal() || layout.rail()) {
                if (icon != null) addRenderableWidget(new IconButton(x, y, size, 26, destination.label, icon, visit).setStyle(style));
                else addRenderableWidget(new TransparentButton(x, y, size, 26, Component.literal(destination.label), visit)
                        .setLineIcon(destination == Page.ROOMS ? MenuIcon.WORLD : destination == Page.ACCOUNT
                                ? MenuIcon.ACCOUNT : MenuIcon.ADMIN).setStyle(style));
            } else if (icon != null) {
                addRenderableWidget(new NavigationButton(x, y, layout.navigationWidth() - 16, destination.label, icon, selected, visit));
            } else {
                var button = place(destination.label, visit, true, x, y, layout.navigationWidth() - 16);
                button.setStyle(style);
                button.setTextLeftAligned(true);
                // 列表与导航沿用菜单已有的线条图标与字体。
                button.setLeadingLineIcon(switch (destination) {
                    case SEARCH -> MenuIcon.TARGET;
                    case QUEUE, LYRICS -> MenuIcon.BOOK;
                    case HISTORY -> MenuIcon.EVENTS;
                    case FAVORITES -> MenuIcon.CROWN;
                    case ROOMS -> MenuIcon.WORLD;
                    case ACCOUNT -> MenuIcon.ACCOUNT;
                    case ADMIN -> MenuIcon.ADMIN;
                    default -> MenuIcon.HOME;
                });
            }
        }
    }

    private void header() {
        addRenderableWidget(new MenuCloseButton(layout.x() + panelWidth() - 34, top() + 1, this));
        place(scopeLabel(), () -> go(Page.SCOPE), view != null, left() + inside() - 164, top() + 7, 68)
                .setStyle(YzuiTheme.ButtonStyle.TEXT);
        place(listening() ? "停止收听" : "开启收听", () -> send(listening() ? Action.OFF : Action.ON, "", ""),
                view != null && view.enabled(), left() + inside() - 92, top() + 7, 64)
                .setStyle(listening() ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.FILLED);
        if (!layout.horizontal()) label(top() + 41, pageHint());
    }

    private String pageHint() {
        return switch (page) {
            case PLAY -> "当前播放与接下来要听的歌曲";
            case SEARCH -> "搜索歌曲、歌手，或直接添加歌曲 / 歌单";
            case QUEUE -> "加入的歌曲将在当前收听范围内依次播放";
            case HISTORY -> "当前收听范围的最近播放记录";
            case FAVORITES -> "来自你的网易云音乐账号";
            case ROOMS -> "和朋友一起听 · 选定房间后再开始收听";
            case ACCOUNT -> "网易云账号与本机音乐服务设置";
            case LYRICS -> "歌词跟随播放进度 · 支持逐字高亮与长句滚动";
            case ADMIN, SERVER_RULES, DETAILS -> "音乐模块与全服权限管理";
            case ROOM_MANAGE, ROOM_RULES -> "选定房间的成员与权限管理";
            case SCOPE -> "选择全服、房间或个人收听";
        };
    }

    private String scopeLabel() {
        String target = view == null ? observedTarget : view.target();
        return target.startsWith("room:") ? "房间 #" + target.substring(5) : target.equals("person") ? "个人收听" : "全服收听";
    }

    private void scopePage() {
        buttons(body(), btn("全服", Action.SERVER, listening()), btn("房间", Action.ROOM, hasRoom()),
                btn("个人", Action.PERSON, listening()));
        label(body() + 34, "当前范围：" + scopeLabel());
        label(body() + 48, hasRoom() ? "选定房间 #" + view.selected() : "请先在房间页创建或加入房间");
    }

    private void play() {
        playY = body();
        heroHeight = Math.min(106, Math.max(42, (footer() - body()) / 2));
        if (footer() - body() < 115) {
            place("添加歌曲", () -> go(Page.SEARCH), permits(MusicOperation.ADD), left(), body() + heroHeight + 3, 72);
            place("待播队列", () -> go(Page.QUEUE), listening(), left() + 78, body() + heroHeight + 3, 72);
            return;
        }
        int y = body() + heroHeight + 8;
        place("待播队列", () -> go(Page.QUEUE), listening(), left(), y, 78).setStyle(YzuiTheme.ButtonStyle.TEXT);
        place("添加歌曲", () -> go(Page.SEARCH), permits(MusicOperation.ADD), left() + inside() - 76, y, 76);
        queueRows(y + 25, false);
    }

    private void lyricsPage() {
        place("精确跳转", this::seek, listening() && permits(MusicOperation.PROGRESS), left(), footer(), 68);
    }

    private void queue(boolean history) {
        int y = body();
        if (!history) {
            boolean removable = listening() && permits(MusicOperation.REMOVE);
            buttons(y, button("添加歌曲", () -> go(Page.SEARCH), permits(MusicOperation.ADD)),
                    button("移除区间", () -> input("移除待播区间",
                            values -> send(Action.REMOVE_RANGE, values.get(0), values.get(1)), "起始序号", "终止序号"), removable),
                    button("更多移除", this::removeOptions, removable));
            y += ROW_STEP;
        }
        queueRows(y, history);
    }

    private void removeOptions() {
        open(new MusicMenuForm(this, "移除队列歌曲", false, List.of("歌曲 ID（清空队列时留空）"),
                List.of(new MusicMenuForm.Submit("按 ID 移除", values -> send(Action.REMOVE_SONG,
                        Long.toString(positive(values.getFirst())), "")),
                        new MusicMenuForm.Submit("清空可移除歌曲", values -> confirm("移除可由你操作的待播歌曲？",
                                () -> send(Action.REMOVE_ALL, "", ""))))));
    }

    private void queueRows(int y, boolean history) {
        if (view == null || !permits(MusicOperation.LIST)) {
            listing(y, List.of(), "当前收听范围不允许查看列表");
            return;
        }
        List<Row> rows = new ArrayList<>();
        if (history) {
            for (int i = 0; i < view.history().size(); i++) rows.add(songRow(view.history().get(i), Integer.toString(i + 1)));
        } else {
            for (int i = 0; i < view.queue().size(); i++) {
                var row = view.queue().get(i);
                int at = i + 1;
                MusicTrack song = row.track();
                rows.add(new Row(song.description(), List.of(
                        button("分享", () -> share(song.id(), false), listening()),
                        button("移除", () -> send(Action.REMOVE_NUMBER, Integer.toString(at), Long.toString(song.id())),
                                row.removable())), song, Integer.toString(at)));
            }
        }
        listing(y, rows, history ? "暂无播放历史" : "待播队列为空");
    }

    private void searchPage() {
        int y = body();
        EditBox query = searchBox = new EditBox(font, left(), y, inside() - 57, ROW_HEIGHT, Component.literal("关键词"));
        query.setHint(Component.literal("搜索歌曲、歌手或专辑"));
        query.setMaxLength(128);
        query.setValue(searchDraft);
        query.setResponder(value -> searchDraft = value);
        query.active = listening();
        addRenderableWidget(query);
        place(searchBusy ? "搜索中" : "搜索", this::search, listening() && !searchBusy, left() + inside() - 51, y, 51);
        buttons(y + ROW_STEP, button("单曲 ID", this::addSongById, permits(MusicOperation.ADD)),
                button("添加歌单", this::addPlaylist, permits(MusicOperation.ADD)),
                button("分享单曲", () -> share(0, false), listening()),
                button("分享歌单", () -> share(0, true), listening()));
        listing(y + ROW_STEP * 2, searchResults.stream().map(song -> songRow(song, "")).toList(),
                searchBusy ? "正在搜索歌曲…" : searched ? "没有找到匹配的歌曲" : "输入关键词查找歌曲");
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
                button("喜欢的音乐", () -> loadFavorites(1), listening() && cookie));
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
        buttons(y, button("上一组", () -> loadFavorites(favoritePage - 1), listening() && !favoriteBusy && favoritePage > 1),
                button("刷新", () -> loadFavorites(favoritePage), listening() && !favoriteBusy),
                button("下一组", () -> loadFavorites(favoritePage + 1), listening() && !favoriteBusy && favoriteMore));
        label(y + ROW_STEP, "我喜欢的音乐 · 第 " + favoritePage + " 组");
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < favoriteResults.size(); i++) {
            rows.add(songRow(favoriteResults.get(i), Integer.toString(favoriteFirst + i)));
        }
        listing(y + ROW_STEP + 13, rows, favoriteBusy ? "正在读取我喜欢的音乐…" : "这一组没有歌曲");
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
        listPage = Math.clamp(listPage, 0, pageCount - 1);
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
        if (searchBusy) return;
        searchBusy = true;
        searched = true;
        int request = ++searchRequest;
        feedback("正在搜索…", false);
        rebuild();
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.search(query, cookie), (tracks, issue) -> {
            if (request != searchRequest) return;
            searchBusy = false;
            searchResults = tracks == null ? List.of() : tracks;
            feedback(issue != null ? issue : "找到 " + searchResults.size() + " 首歌曲", issue != null);
            if (page == Page.SEARCH) {
                listPage = 0;
                listOffset = 0;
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
        if (favoriteBusy || sourcePage < 1) return;
        favoriteBusy = true;
        go(Page.FAVORITES);
        int request = ++favoriteRequest;
        feedback("正在读取我喜欢的音乐…", false);
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.favorites(sourcePage, cookie), (result, issue) -> {
            if (request != favoriteRequest) return;
            favoriteBusy = false;
            if (!cookie.equals(NetMusicClientConfig.cookie())) {
                favoriteResults = List.of();
                if (minecraft.gui.screen() == this) rebuild();
                return;
            }
            if (issue != null || result == null) {
                feedback(issue == null ? "无法读取我喜欢的音乐" : issue, true);
                rebuild();
                return;
            }
            favoriteResults = result.tracks();
            favoriteMore = result.more();
            favoriteFirst = result.firstIndex();
            favoritePage = sourcePage;
            feedback("", false);
            if (page == Page.FAVORITES) {
                listOffset = 0;
                rebuild();
            }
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
        return new Row(song.description(), List.of(
                button("加入队列", () -> add(() -> List.of(song)), permits(MusicOperation.ADD)),
                button("分享", () -> share(song.id(), false), listening())), song, prefix);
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

    private void listing(int y, List<Row> rows, String message) {
        listY = y;
        rowTotal = rows.size();
        tableHeader = rows.stream().anyMatch(row -> row.track != null);
        int startY = y + (tableHeader ? 14 : 0);
        rowAreaBottom = footer() - 2;
        visibleRows = Math.max(0, (rowAreaBottom - startY) / layout.rowStep());
        if (rows.isEmpty()) {
            String hint = switch (page) {
                case PLAY, QUEUE -> listening() ? "从搜索中添加歌曲，或导入一张歌单" : "开启收听后即可添加和播放歌曲";
                case SEARCH -> searched ? "试试其他关键词，或使用歌曲 ID 添加" : "输入歌曲名或歌手名，按 Enter 搜索";
                case FAVORITES -> "确认已登录网易云，也可以重新读取这一组";
                case ROOMS -> "创建房间，或用朋友提供的房间 ID 加入";
                case HISTORY -> "歌曲播放后会出现在这里";
                default -> "";
            };
            empty = new Empty(y, message, hint);
            return;
        }
        if (visibleRows == 0) return;
        listOffset = Math.clamp(listOffset, 0, Math.max(0, rows.size() - visibleRows));
        pageCount = Math.max(1, (rows.size() + visibleRows - 1) / visibleRows);
        for (int i = listOffset; i < Math.min(listOffset + visibleRows, rows.size()); i++) {
            Row row = rows.get(i);
            int at = startY + (i - listOffset) * layout.rowStep();
            int used = 0;
            for (int j = row.actions.size() - 1; j >= 0; j--) {
                Button button = row.actions.get(j);
                int buttonWidth = row.track != null ? 24 : Math.min(76, font.width(button.label) + 16);
                used += buttonWidth + 4;
                var control = place(button.label, button.action, button.active,
                        left() + inside() - used + 4, at + (layout.rowStep() - ROW_HEIGHT) / 2, buttonWidth);
                control.setStyle(YzuiTheme.ButtonStyle.TEXT);
                if (row.track != null) control.setLineIcon(switch (button.label) {
                    case "加入队列" -> MenuIcon.PLUS;
                    case "移除" -> MenuIcon.TRASH;
                    default -> MenuIcon.SHARE;
                });
            }
            paintedRows.add(new PaintedRow(row, at, inside() - used - 5));
        }
        pageControls();
    }

    private void pageControls() {
        if (pageCount <= 1) return;
        boolean details = page == Page.DETAILS;
        int maximum = details ? pageCount - 1 : Math.max(0, rowTotal - visibleRows);
        int current = details ? listPage : listOffset;
        place("上一页", () -> {
            if (details) listPage = Math.max(0, listPage - 1);
            else listOffset = Math.max(0, listOffset - visibleRows);
            rebuild();
        }, current > 0, left(), footer(), 24).setLineIcon(MenuIcon.CHEVRON_LEFT).setStyle(YzuiTheme.ButtonStyle.TEXT);
        place("下一页", () -> {
            if (details) listPage = Math.min(maximum, listPage + 1);
            else listOffset = Math.min(maximum, listOffset + visibleRows);
            rebuild();
        }, current < maximum, left() + inside() - 24, footer(), 24)
                .setLineIcon(MenuIcon.CHEVRON_RIGHT).setStyle(YzuiTheme.ButtonStyle.TEXT);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0 && x >= left() && x <= left() + inside() && y >= listY && y < rowAreaBottom
                && (rowTotal > visibleRows || page == Page.DETAILS && pageCount > 1)) {
            int direction = vertical > 0 ? -1 : 1;
            if (page == Page.DETAILS) listPage = Math.clamp(listPage + direction, 0, pageCount - 1);
            else listOffset = Math.clamp(listOffset + direction, 0, Math.max(0, rowTotal - visibleRows));
            rebuild();
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private IconButton iconButton(String caption, Icon icon, Runnable run, boolean active, int x, int y, int size) {
        var button = new IconButton(x, y, size, caption, icon, run);
        button.active = active;
        return addRenderableWidget(button);
    }

    private void playerControls() {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int center = layout.x() + panelWidth() / 2;
        int y = layout.playerY();
        iconButton(observedPlaying ? "暂停" : "播放", observedPlaying ? Icon.PAUSE : Icon.PLAY,
                () -> send(observedPlaying ? Action.PAUSE : Action.PLAY, "", ""),
                listening() && permits(observedPlaying ? MusicOperation.PAUSE : MusicOperation.PLAY),
                center - 14, y + 4, 28).setStyle(YzuiTheme.ButtonStyle.FILLED);
        iconButton("下一首", Icon.NEXT, () -> send(Action.NEXT, "", ""),
                listening() && permits(MusicOperation.NEXT), center + 19, y + 7, 22);
        iconButton("歌词", Icon.LYRICS, () -> go(Page.LYRICS), track != null,
                layout.x() + panelWidth() - 112, y + 7, 22);
        iconButton("设置音量", Icon.VOLUME, this::volume, true,
                layout.x() + panelWidth() - 86, y + 7, 22);
        volumeSlider = addRenderableWidget(new Slider(layout.x() + panelWidth() - 60, y + 11, 48,
                NetMusicClientConfig.volume() / 100.0, value -> "音量 " + Math.round(value * 100) + "%",
                value -> NetMusicClientConfig.setVolume((int) Math.round(value * 100))));
        int length = track == null ? 1 : track.durationMs();
        String target = state == null ? "" : state.target();
        long occurrence = state == null ? 0 : state.occurrence();
        long revision = state == null ? 0 : state.seekRevision();
        long trackId = track == null ? 0 : track.id();
        progressSlider = addRenderableWidget(new Slider(layout.x() + 54,
                y + layout.playerHeight() - 18, panelWidth() - 108,
                track == null ? 0 : (double) NetMusicClient.displayPosition() / length,
                value -> "播放进度 " + MusicTrack.formatTime((long) (value * length)) + " / " + MusicTrack.formatTime(length),
                value -> {
                    var current = NetMusicClient.state();
                    if (current == null || current.track() == null || current.track().id() != trackId
                            || current.occurrence() != occurrence || current.seekRevision() != revision
                            || !current.target().equals(target) || !listening() || !permits(MusicOperation.PROGRESS)) {
                        feedback("歌曲、收听范围或权限已变化，请重新调整进度", true);
                        return;
                    }
                    send(Action.SEEK_BEGIN, target, Long.toString((long) (value * length) / 1000), "");
                }));
        progressSlider.active = track != null && listening() && permits(MusicOperation.PROGRESS);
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
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        float partialTick = graphics.partialTicks();
        YzuiMenuPanel.card(graphics, layout.x(), top(), panelWidth(), panelHeight());
        if (!layout.horizontal()) {
            if (!layout.rail()) {
                Icon.NOTE.draw(graphics, layout.x() + 14, top() + 13, YzuiTheme.primary());
                YzuiTheme.label(graphics, font, title, layout.x() + 38, top() + 16,
                        layout.navigationWidth() - 48, YzuiTheme.text(), false);
            } else Icon.NOTE.draw(graphics, layout.x() + 13, top() + 14, YzuiTheme.primary());
            graphics.fill(layout.x() + layout.navigationWidth(), top() + 14,
                    layout.x() + layout.navigationWidth() + 1, layout.playerY() - 12,
                    YzuiTheme.alpha(YzuiTheme.outlineVariant(), 0.45f));
        }
        String heading = page == Page.PLAY ? "正在播放" : page.label;
        YzuiTheme.label(graphics, font, Component.literal(heading).withStyle(ChatFormatting.BOLD),
                left(), top() + 13, Math.max(20, inside() - 170), YzuiTheme.text(), false);
        for (Label label : labels) YzuiTheme.label(graphics, font, label.text, left() + 3, label.y,
                inside() - 6, YzuiTheme.textMuted(), false);
        if (playY >= 0) renderNowPlaying(graphics);
        if (page == Page.LYRICS) renderLyrics(graphics);
        renderRows(graphics, mouseX, mouseY);
        renderEmpty(graphics);
        for (int i = 0; i < detailPageSize() && listPage * detailPageSize() + i < detailLines.size(); i++) {
            graphics.text(font, detailLines.get(listPage * detailPageSize() + i), left() + 3,
                    detailY + i * 12, YzuiTheme.text(), false);
        }
        if (pageCount > 1) {
            String count = page == Page.DETAILS ? (listPage + 1) + " / " + pageCount
                    : (listOffset + 1) + "–" + Math.min(rowTotal, listOffset + visibleRows) + " / " + rowTotal;
            YzuiTheme.label(graphics, font, Component.literal(count), left() + 28, footer() + 6,
                    inside() - 56, YzuiTheme.textMuted(), true);
        }
        renderFeedback(graphics, mouseX, mouseY);
        renderPlayer(graphics, mouseX, mouseY);
        super.extractRenderState(graphics);
    }

    private void renderFeedback(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        String note = feedback;
        if (note.isBlank() && view == null) note = ClientPlayNetworking.canSend(Request.ID)
                ? "正在读取音乐状态…" : "当前服务器不支持音乐菜单";
        if (note.isBlank()) return;
        int y = layout.playerY() - 11;
        YzuiTheme.label(graphics, font, Component.literal(note.replace('\n', ' ')), left() + 3, y,
                inside() - 6, error ? YzuiTheme.warning() : YzuiTheme.textMuted(), false);
        if (mouseX >= left() && mouseX < left() + inside() && mouseY >= y - 1 && mouseY < y + 10)
            graphics.setTooltipForNextFrame(font, Component.literal(note), mouseX, mouseY);
    }

    private void renderRows(GuiGraphicsExtractor g, int mx, int my) {
        if (tableHeader && !paintedRows.isEmpty()) {
            YzuiTheme.label(g, font, Component.literal("歌曲 / 歌手"), left() + 26, listY,
                    inside() - 100, YzuiTheme.textMuted(), false);
        }
        for (PaintedRow painted : paintedRows) {
            Row row = painted.row;
            int y = painted.y;
            boolean hover = mx >= left() && mx < left() + inside() && my >= y && my < y + layout.rowStep();
            if (hover) RoundedRect.fillOrSquare(g, left(), y, inside(), layout.rowStep() - 1, 6,
                    YzuiTheme.alpha(YzuiTheme.primaryContainer(), 0.3f));
            if (row.track == null) {
                YzuiTheme.label(g, font, Component.literal(row.label), left() + 8, y + (layout.rowStep() - font.lineHeight) / 2,
                        painted.textWidth - 8, YzuiTheme.text(), false);
            } else {
                MusicTrack song = row.track;
                int titleX = left() + 27;
                int titleWidth = Math.max(1, painted.textWidth - 68);
                YzuiTheme.label(g, font, Component.literal(row.number), left() + 4, y + 8, 21, YzuiTheme.textMuted(), true);
                YzuiTheme.label(g, font, Component.literal(song.name()), titleX, y + 3, titleWidth, YzuiTheme.text(), false);
                YzuiTheme.label(g, font, Component.literal(song.artists()), titleX, y + 15, titleWidth, YzuiTheme.textMuted(), false);
                YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(song.durationMs())),
                        left() + painted.textWidth - 38, y + 8, 36, YzuiTheme.textMuted(), true);
            }
            g.fill(left() + 4, y + layout.rowStep() - 1, left() + inside() - 4, y + layout.rowStep(),
                    YzuiTheme.alpha(YzuiTheme.outlineVariant(), 0.2f));
            if (hover && mx < left() + painted.textWidth)
                g.setTooltipForNextFrame(font, Component.literal(row.label), mx, my);
        }
    }

    private void renderEmpty(GuiGraphicsExtractor g) {
        if (empty == null) return;
        int available = footer() - empty.y;
        int y = empty.y + Math.max(2, (available - 32) / 3);
        YzuiTheme.label(g, font, Component.literal(empty.title), left() + 8, y, inside() - 16, YzuiTheme.text(), true);
        if (available > 34) YzuiTheme.wrapped(g, font, Component.literal(empty.hint), left() + 16, y + 16,
                inside() - 32, 2, YzuiTheme.textMuted());
    }

    private void cover(GuiGraphicsExtractor g, MusicTrack track, int x, int y, int size) {
        var presentation = track == null ? null : MusicHudPresentation.forTrack(track.id());
        var cover = presentation == null ? null : presentation.cover();
        if (cover != null) {
            g.blit(GuiPipeline.TEXTURED, cover.texture(), x, y, 0, 0, size, size,
                    cover.width(), cover.height(), cover.width(), cover.height(), YzuiTheme.alpha(0xFFFFFFFF, 1f));
        } else {
            RoundedRect.fillOrSquare(g, x, y, size, size, 8, YzuiTheme.alpha(YzuiTheme.primaryContainer(), 0.45f));
            Icon.NOTE.draw(g, x + (size - 16) / 2, y + (size - 16) / 2, YzuiTheme.primary());
        }
    }

    private void renderNowPlaying(GuiGraphicsExtractor g) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int size = Math.min(96, heroHeight - 4);
        cover(g, track, left(), playY, size);
        int x = left() + size + 14;
        int extent = inside() - size - 14;
        YzuiTheme.label(g, font, Component.literal(track == null ? "准备好，听点音乐" : track.name())
                .withStyle(ChatFormatting.BOLD), x, playY + 4, extent, YzuiTheme.text(), false);
        YzuiTheme.label(g, font, Component.literal(track == null ? "从搜索中添加你想听的歌曲" : track.artists()),
                x, playY + 19, extent, YzuiTheme.textMuted(), false);
        if (heroHeight > 56) {
            String status = !listening() ? "未开启收听" : track == null ? "等待歌曲" : state.playing() ? "播放中" : "已暂停";
            YzuiTheme.label(g, font, Component.literal(scopeLabel() + " · " + status), x, playY + 38,
                    extent, YzuiTheme.textMuted(), false);
        }
        var presentation = track == null ? null : MusicHudPresentation.forTrack(track.id());
        if (heroHeight > 76 && presentation != null && presentation.lyricsReady()) {
            var timeline = presentation.lyrics();
            int index = timeline.indexAt(NetMusicClient.displayPosition());
            YzuiTheme.label(g, font, Component.literal(timeline.line(index)), x, playY + 61,
                    extent, YzuiTheme.primary(), false);
        }
    }

    private void renderLyrics(GuiGraphicsExtractor g) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        var presentation = track == null ? null : MusicHudPresentation.forTrack(track.id());
        if (track == null || presentation == null || !presentation.lyricsReady() || presentation.lyrics().cues().isEmpty()) {
            String message = track == null ? "播放一首歌曲，歌词会显示在这里"
                    : presentation == null || !presentation.lyricsReady() ? "正在加载歌词…" : "这首歌曲暂无歌词";
            YzuiTheme.label(g, font, Component.literal(message), left() + 8,
                    body() + Math.max(0, (footer() - body()) / 3), inside() - 16, YzuiTheme.textMuted(), true);
            return;
        }
        int lyricX = left();
        int lyricWidth = inside();
        if (inside() > 380) {
            int size = Math.min(138, Math.min(inside() / 3, footer() - body() - 36));
            if (size > 40) {
                cover(g, track, left(), body(), size);
                YzuiTheme.label(g, font, Component.literal(track.name()), left(), body() + size + 10,
                        size, YzuiTheme.text(), false);
                YzuiTheme.label(g, font, Component.literal(track.artists()), left(), body() + size + 23,
                        size, YzuiTheme.textMuted(), false);
                lyricX += size + 28;
                lyricWidth -= size + 28;
            }
        }
        var timeline = presentation.lyrics();
        long position = NetMusicClient.displayPosition();
        int index = timeline.indexAt(position);
        int step = 23;
        int center = body() + Math.max(0, (footer() - body() - font.lineHeight) / 2);
        long elapsed = index < 0 ? 0 : position - timeline.cues().get(index).timeMs();
        boolean animated = !GuiAnimationController.prefersStaticVisuals();
        float transition = lyricMotion.transition(timeline, state.target(), state.occurrence(),
                state.seekRevision(), index, elapsed, animated);
        int shift = Math.round(step * (1 - transition));
        g.enableScissor(lyricX, body(), lyricX + lyricWidth, footer() - 2);
        try {
            for (int i = Math.max(0, index - 4); i < Math.min(timeline.cues().size(), index + 5); i++) {
                int y = center + (i - index) * step + shift;
                if (y < body() - font.lineHeight || y > footer()) continue;
                if (i == index) {
                    MusicHudRenderer.drawCue(g, font, timeline, i, position, track.durationMs(),
                            lyricX, y, lyricWidth, 1f, animated);
                } else {
                    float opacity = Math.max(0.28f, 0.7f - Math.abs(i - index) * 0.14f);
                    YzuiTheme.label(g, font, Component.literal(timeline.line(i)), lyricX, y, lyricWidth,
                            YzuiTheme.alpha(YzuiTheme.textMuted(), opacity), false);
                }
            }
        } finally { g.disableScissor(); }
    }

    private void renderPlayer(GuiGraphicsExtractor g, int mx, int my) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int x = layout.x(), y = layout.playerY();
        g.fill(x + 12, y, x + panelWidth() - 12, y + 1, YzuiTheme.alpha(YzuiTheme.outlineVariant(), 0.55f));
        int size = layout.playerHeight() < 58 ? 26 : 30;
        cover(g, track, x + 12, y + 5, size);
        int textX = x + 50, textWidth = panelWidth() / 2 - 76;
        String name = track == null ? "暂无歌曲" : track.name();
        YzuiTheme.label(g, font, Component.literal(name), textX, y + 7, textWidth, YzuiTheme.text(), false);
        YzuiTheme.label(g, font, Component.literal(track == null ? "添加一首，开始收听" : track.artists()),
                textX, y + 20, textWidth, YzuiTheme.textMuted(), false);
        if (track != null && mx >= x + 12 && mx < textX + textWidth && my >= y + 4 && my < y + 32)
            g.setTooltipForNextFrame(font, Component.literal(track.description()), mx, my);
        long position = track == null ? 0 : NetMusicClient.displayPosition();
        if (progressSlider != null) {
            progressSlider.sync(track == null ? 0 : (double) position / track.durationMs());
            if (progressSlider.dragging() && track != null) position = (long) (progressSlider.position() * track.durationMs());
        }
        if (volumeSlider != null) volumeSlider.sync(NetMusicClientConfig.volume() / 100.0);
        int timingY = y + layout.playerHeight() - 15;
        YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(position)), x + 12, timingY, 38, YzuiTheme.textMuted(), true);
        YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(track == null ? 0 : track.durationMs())),
                x + panelWidth() - 50, timingY, 38, YzuiTheme.textMuted(), true);
    }
}
