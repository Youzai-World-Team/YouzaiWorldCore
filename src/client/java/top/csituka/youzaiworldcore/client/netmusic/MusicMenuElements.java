package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.ClientNotice;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.netmusic.MusicMenuControls.Slider;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiLoadingIndicator;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiViewport;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.element.MenuLayout;
import top.csituka.youzaiworldcore.client.screen.element.MenuWorkspace;
import top.csituka.youzaiworldcore.client.screen.widget.ConfirmationDialog;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiListButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiScrollButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import top.csituka.youzaiworldcore.netmusic.MusicOperation;
import top.csituka.youzaiworldcore.netmusic.MusicTrack;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Action;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerRequest;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerReply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerRow;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Reply;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Request;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.View;

/** Shift+F 音乐页。共享操作由服务端确认，账户和密钥操作留在本机。 */
@SuppressWarnings("null")
public final class MusicMenuElements implements MenuWorkspace {
    /** 页头为加载提示、收听范围和开关保留的宽度。 */
    private static final int HEADER_CONTROLS = 180;
    private static final int ROW_HEIGHT = 20;
    private static final int ROW_STEP = MusicMenuLayout.ACTION_STEP;
    private static final int FOOTER_ICON = 24;
    private static final int FOOTER_SLOT = FOOTER_ICON + 4;
    private static final List<Page> NAVIGATION = List.of(Page.PLAY, Page.SEARCH, Page.QUEUE, Page.HISTORY,
            Page.FAVORITES, Page.ROOMS, Page.ACCOUNT, Page.ADMIN);
    private static int sequence;

    private enum Page {
        PLAY("播放"), SEARCH("搜索"), ROOMS("房间"), ACCOUNT("账户"), ADMIN("管理"),
        QUEUE("待播队列"), HISTORY("播放历史"), FAVORITES("我喜欢的音乐"),
        ARTIST("歌手详情"), CREDITS("演唱歌手"),
        SCOPE("收听范围"), ROOM_MANAGE("房主管理"), ROOM_RULES("成员权限"), SERVER_RULES("全服权限"), DETAILS("查询结果");

        final String label;

        Page(String label) { this.label = label; }

        int navigationIndex() {
            int index = NAVIGATION.indexOf(this);
            return index >= 0 ? index : NAVIGATION.indexOf(tab());
        }

        Page tab() {
            return switch (this) {
                case QUEUE, HISTORY, SCOPE -> PLAY;
                case ROOM_MANAGE, ROOM_RULES -> ROOMS;
                case FAVORITES -> ACCOUNT;
                case ARTIST, CREDITS -> SEARCH;
                case SERVER_RULES, DETAILS -> ADMIN;
                default -> this;
            };
        }
    }

    private record Button(String label, Runnable action, boolean active) {}
    private record Row(String label, List<Button> actions, MusicTrack track, String number, MusicArtist artist) {
        Row(String label, List<Button> actions) { this(label, actions, null, "", null); }
        Row(String label, List<Button> actions, MusicTrack track, String number) {
            this(label, actions, track, number, null);
        }
    }
    private record ArtistTarget(MusicArtist artist, long songId) {}
    private record Origin(Page page, int offset, int listPage, boolean lyrics, MusicTrack credits,
            ArtistTarget target, MusicArtist.Profile profile) {}
    private record PaintedRow(Row row, int index, int textWidth, List<YzuiScrollButton> controls) {}
    private record Empty(int y, String title, String hint) {}
    private record Label(Component text, int y) {}

    /** 只保留一页的可见内容。离场时所有控件已经从输入和旁白树移除，行位置保持最后一帧。 */
    private static final class Pane {
        final Page page;
        final MusicMenuLayout layout;
        final List<AbstractWidget> fixed = new ArrayList<>();
        Slider progressSlider, volumeSlider;
        LyricViewerLayout lyrics;
        TransparentButton follow, translation, pure;
        final List<MusicArtistLink> albumArtists = new ArrayList<>();
        final List<MusicArtistLink> playerArtists = new ArrayList<>();
        Playback playback;
        final List<Label> labels = new ArrayList<>();
        final List<AbstractWidget> widgets = new ArrayList<>();
        final List<PaintedRow> rows = new ArrayList<>();
        List<FormattedCharSequence> details = List.of();
        Empty empty;
        boolean loading;
        Component count;
        int listY, rowsTop, rowsBottom, scrollPixels, maxScrollPixels, heroHeight;
        boolean tableHeader;
        MusicArtist.Profile profile;
        int profileHeight;

        Pane(Page page, MusicMenuLayout layout) {
            this.page = page;
            this.layout = layout;
        }

        /** 仅收藏切组和管理员查询结果需要在正文下方留出操作行。 */
        int listBottom() {
            return page == Page.FAVORITES || page == Page.DETAILS ? layout.footerY() - 2 : layout.pageBottom();
        }
    }

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Font font = minecraft.font;
    private final List<AbstractWidget> pageWidgets = new ArrayList<>();
    private MenuScreen menu;
    private int width, height;
    private final YzuiPageMotion<Pane> motion = new YzuiPageMotion<>();
    private final List<YzuiListButton> navigation = new ArrayList<>();
    private final Object playPress = new Object(), searchPress = new Object();
    private final Object coverPress = new Object();
    private boolean fullscreenLyrics;
    private int searchCursor;
    private Pane pane;
    private YzuiPageWindow window;
    private final LyricViewerLines lines = new LyricViewerLines();
    private final LyricBackdrop backdrop = new LyricBackdrop();
    private final LyricViewerMotion.Glide pureMotion = new LyricViewerMotion.Glide(0, 510);
    private final LyricViewerMotion.Glide translationMotion = new LyricViewerMotion.Glide(1, 380);
    private boolean pureLyrics;
    private boolean showTranslation = true;
    private final LyricViewerMotion viewer = new LyricViewerMotion();
    private Pane otherLayer;
    private MusicMenuLayout layout;
    private EditBox searchBox;
    private final YzuiScroll rowScroll = new YzuiScroll();
    private List<Row> listRows = List.of();
    private int listOffset;
    private int visibleRows;
    private boolean searchBusy;
    private boolean favoriteBusy;
    private boolean accountBusy;
    private boolean searched;
    private long observedTrack;
    private long observedOccurrence;
    private long observedSeekRevision;
    private String observedTarget = "";
    private String observedCookie = "";
    private Page page = Page.PLAY;
    private View view;
    private int pending;
    private int detailRequest;
    private int backgroundRequest;
    private boolean observedPlaying;
    private int networkTicks;
    private int listPage;
    private int pageCount = 1;
    private String details = "";
    private String feedback = "";
    private boolean error;
    private String searchDraft = "";
    private List<MusicTrack> searchResults = List.of();
    private boolean searchArtists;
    private List<MusicArtist> artistResults = List.of();
    private final ArrayDeque<Origin> origins = new ArrayDeque<>();
    private ArtistTarget artistTarget;
    private MusicArtist.Profile profile;
    private MusicTrack credits;
    private int artistRequest;
    private boolean artistBusy;
    private String artistIssue = "";
    private List<MusicTrack> favoriteResults = List.of();
    private int favoritePage = 1;
    private int favoriteFirst = 1;
    private boolean favoriteMore;
    private int searchRequest;
    private int favoriteRequest;

    /** 只向当前已经进入的音乐子页投递消息，切页预览和返回中的旧页都不接收。 */
    static @Nullable MusicMenuElements active(@Nullable Screen screen) {
        return screen instanceof MenuScreen host && host.activePage() instanceof MusicMenuElements music ? music : null;
    }

    @Override public String getTitleText() { return I18n.get("screen.youzaiworldcore.navigation.music"); }
    @Override public String getSubtitleText() { return null; }
    @Override public boolean isRoot() { return false; }
    @Override public int headerControlsWidth() { return HEADER_CONTROLS; }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        menu = screen;
        this.width = width;
        this.height = height;
        finishTransitions();
        layout = MusicMenuLayout.fit(width, height, YzuiViewport.scale(screen));
        window = layout.pageWindow();
        navigation.clear();
        rebuild();
        return pageWidgets;
    }

    @Override
    public void onShown() {
        if (ClientPlayNetworking.canSend(Request.ID)) {
            send(Action.VIEW, "", "");
            if (view == null) rebuild();
        }
    }

    @Override
    public void onHidden(MenuScreen screen) {
        cancelPrompt();
        finishTransitions();
        pending = 0;
        searchRequest++;
        favoriteRequest++;
        artistRequest++;
        searchBusy = favoriteBusy = artistBusy = accountBusy = false;
    }

    private void finishTransitions() {
        motion.finish();
        viewer.finish();
        pureMotion.snap(pureLyrics ? 1 : 0);
        translationMotion.snap(showTranslation ? 1 : 0);
        otherLayer = null;
    }

    @Override
    public void tick() {
        var state = NetMusicClient.state();
        long track = state == null || state.track() == null ? 0 : state.track().id();
        boolean playing = state != null && state.playing();
        String target = state == null ? "" : state.target();
        if (observedPlaying != playing || observedTrack != track || !observedTarget.equals(target)
                || observedOccurrence != (state == null ? 0 : state.occurrence())
                || observedSeekRevision != (state == null ? 0 : state.seekRevision())
                || !observedCookie.equals(NetMusicClientConfig.cookie())) rebuild();
        if (pending != 0 && ++networkTicks >= 100) {
            boolean waiting = view == null || pending == detailRequest;
            if (pending != backgroundRequest) ClientNotice.MUSIC.show("音乐操作响应超时，请重试");
            pending = 0;
            networkTicks = 0;
            if (waiting) rebuild();
        } else if (pending == 0 && ++networkTicks >= 60 && ClientPlayNetworking.canSend(Request.ID)) {
            send(Action.VIEW, "", "");
            backgroundRequest = pending;
            if (view == null) {
                feedback("", false);
                rebuild();
            }
        }
    }

    void reply(Reply reply) {
        if (reply.requestId() != 0 && pending != reply.requestId()) return;
        if (reply.requestId() != 0) pending = 0;
        boolean changed = !reply.view().equals(view);
        view = reply.view();
        // 停止收听后本机请求不会再回调，立即结束对应页的等待状态。
        if (!view.listening() && (searchBusy || artistBusy || favoriteBusy || accountBusy)) {
            artistRequest++;
            artistBusy = false;
            searchRequest++;
            favoriteRequest++;
            searchBusy = favoriteBusy = accountBusy = false;
            changed = true;
        }
        if (!reply.message().isEmpty()) feedback(reply.message(), reply.failed());
        if (page == Page.DETAILS && reply.requestId() > 0 && reply.requestId() == detailRequest) {
            details = reply.message();
            listPage = 0;
            changed = true;
        }
        if (changed) {
            Page previous = page;
            if (!view.administrator() && page.tab() == Page.ADMIN) page = Page.PLAY;
            if (!ownsSelected() && (page == Page.ROOM_MANAGE || page == Page.ROOM_RULES)) page = Page.ROOMS;
            if (page != previous) motion.finish();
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
        if (next != Page.ARTIST && next != Page.CREDITS) {
            origins.clear();
            artistRequest++;
            artistBusy = false;
            profile = null;
            artistTarget = null;
            credits = null;
        }
        if (page != next) {
            motion.startPage(page.navigationIndex(), next.navigationIndex(), window.travel(), pane, System.nanoTime());
        }
        page = next;
        listPage = 0;
        listOffset = 0;
        rebuild();
    }

    @Override
    public boolean handleBack() {
        if (closingLyrics()) return true;
        if (fullscreenLyrics) {
            toggleLyrics();
            return true;
        }
        switch (page) {
            case ARTIST, CREDITS -> backFromArtist();
            case QUEUE, HISTORY, SCOPE -> go(Page.PLAY);
            case FAVORITES -> go(Page.ACCOUNT);
            case ROOM_MANAGE -> go(Page.ROOMS);
            case ROOM_RULES -> go(Page.ROOM_MANAGE);
            case SERVER_RULES, DETAILS -> go(Page.ADMIN);
            default -> { return false; }
        }
        return true;
    }

    private int left() { return layout.contentX(); }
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
        boolean searchFocused = searchBox != null && menu.getFocused() == searchBox;
        if (searchBox != null) searchCursor = searchBox.getCursorPosition();
        int focused = navigation.indexOf(menu.getFocused());
        pageWidgets.clear();
        if (pane != null && !pane.playback.matches()) lines.clear();
        pane = new Pane(page, fullscreenLyrics ? MusicMenuLayout.lyrics(width, height) : layout);
        listRows = List.of();
        searchBox = null;
        visibleRows = 0;
        pageCount = 1;
        var state = NetMusicClient.state();
        observedPlaying = state != null && state.playing();
        observedTrack = state == null || state.track() == null ? 0 : state.track().id();
        observedOccurrence = state == null ? 0 : state.occurrence();
        observedSeekRevision = state == null ? 0 : state.seekRevision();
        observedTarget = state == null ? "" : state.target();
        pane.playback = new Playback(observedTrack, observedOccurrence, observedSeekRevision, observedTarget);
        String cookie = NetMusicClientConfig.cookie();
        if (!observedCookie.isEmpty() && !observedCookie.equals(cookie)) {
            // 账户改变后，旧收藏和迟到的回复都不再属于本次会话。
            favoriteRequest++;
            favoriteBusy = favoriteMore = accountBusy = false;
            favoriteResults = List.of();
            favoritePage = favoriteFirst = 1;
        }
        observedCookie = cookie;
        if (fullscreenLyrics) {
            // 保留原分页、列表位置和输入草稿，仅注册全屏歌词的控件。
            lyricControls();
            playerControls();
            menu.refreshPageButtons(this);
            return;
        }
        navigation();
        header();
        if (view == null && (pending != 0 || menu.activePage() != this && ClientPlayNetworking.canSend(Request.ID))) {
            loading(body());
        } else switch (page) {
            case PLAY -> play();
            case QUEUE -> queue(false);
            case HISTORY -> queue(true);
            case SEARCH -> searchPage();
            case ARTIST -> artistPage();
            case CREDITS -> creditsPage();
            case FAVORITES -> favoritesPage();
            case ROOMS -> rooms();
            case ROOM_MANAGE -> manageRoom();
            case ROOM_RULES -> rules(true);
            case ACCOUNT -> account();
            case ADMIN -> administration();
            case SERVER_RULES -> rules(false);
            case DETAILS -> showDetails();
            case SCOPE -> scopePage();
        }
        playerControls();
        if (searchBox != null) searchBox.setCursorPosition(searchCursor);
        menu.refreshPageButtons(this);
        if (menu.activePage() != this) return;
        if (searchFocused && searchBox != null) menu.setFocused(searchBox);
        else if (focused >= 0 && focused < navigation.size()) menu.setFocused(navigation.get(focused));
    }

    private void navigation() {
        int count = NAVIGATION.size() - (view != null && view.administrator() ? 0 : 1);
        // 复用按钮，使选中状态、键盘焦点和按下涟漪能跨越正文重建。
        if (navigation.size() != count) navigation.clear();
        for (int i = 0; i < count; i++) {
            if (navigation.size() <= i) navigation.add(navigationButton(i, count));
            var button = navigation.get(i);
            button.setSelected(i == page.navigationIndex());
            fixed(button);
        }
    }

    private void visit(Page destination) {
        if (destination == Page.FAVORITES && NetMusicClientConfig.cookie().isBlank()) {
            promptLogin(false);
        } else if (destination == Page.FAVORITES && favoriteResults.isEmpty() && !favoriteBusy) {
            loadFavorites(1);
        } else if (page != destination) go(destination);
    }

    boolean promptVisible() {
        return menu.hasDialog();
    }

    void cancelPrompt() {
        menu.closeDialog();
    }

    void showLogin() {
        if (listening() && !promptVisible()) showPrompt(new MusicLoginDialog(menu).dialog);
    }

    void showPrompt(ConfirmationDialog dialog) {
        cancelPrompt();
        finishTransitions();
        menu.clearFocus();
        menu.setDragging(false);
        menu.showDialog(dialog);
    }

    private void promptLogin(boolean expired) {
        String message = expired ? "登录已失效，请先登出再重新扫码。" : "登录后才能查看「我喜欢的音乐」。";
        showPrompt(new ConfirmationDialog("登录网易云", new String[]{message, "是否前往账户页？"},
                "确定", "取消", () -> go(Page.ACCOUNT), null));
    }

    private YzuiListButton navigationButton(int index, int count) {
        Page destination = NAVIGATION.get(index);
        MdiIcon icon = switch (destination) {
            case PLAY -> MdiIcon.NOTE;
            case SEARCH -> MdiIcon.SEARCH;
            case QUEUE -> MdiIcon.QUEUE;
            case HISTORY -> MdiIcon.HISTORY;
            case FAVORITES -> MdiIcon.HEART;
            case ROOMS -> MdiIcon.WORLD;
            case ACCOUNT -> MdiIcon.ACCOUNT;
            case ADMIN -> MdiIcon.ADMIN;
            default -> MdiIcon.HOME;
        };
        var item = layout.navigationItem(index, count);
        var button = new YzuiListButton(item.x(), item.y(), item.width(), item.height(),
                Component.literal(destination.label), item.shape(), () -> visit(destination));
        button.setTextColor(() -> index == page.navigationIndex()
                ? YzuiTheme.buttonText(YzuiTheme.ButtonStyle.TONAL, true) : YzuiTheme.text());
        if (layout.horizontal() || layout.rail()) button.setIcon(icon);
        else {
            button.setLeadingIcon(icon);
            button.setTooltip(Tooltip.create(button.getMessage()));
        }
        return button;
    }

    private void header() {
        int right = new MenuLayout(width, height).closeX() - 8;
        fixed(control(scopeLabel(), () -> go(Page.SCOPE), view != null, right - 136, 14, 68))
                .setStyle(YzuiTheme.ButtonStyle.TEXT);
        fixed(control(listening() ? "停止收听" : "开启收听", () -> send(listening() ? Action.OFF : Action.ON, "", ""),
                view != null && view.enabled(), right - 64, 14, 64))
                .withoutRipple()
                .setStyle(listening() ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.FILLED);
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
        int available = pane.listBottom() - body();
        int heroHeight = pane.heroHeight = Math.min(106, Math.max(42, available / 2));
        int size = Math.min(96, heroHeight - 4);
        var state = NetMusicClient.state();
        if (state != null && state.track() != null) {
            artistLinks(state.track(), left() + size + 14, body() + 18, inside() - size - 14, false,
                    0, height, this::paneWidget);
        }
        if (available < 115) {
            place("添加歌曲", () -> go(Page.SEARCH), permits(MusicOperation.ADD), left(), body() + heroHeight + 3, 72);
            place("待播队列", () -> go(Page.QUEUE), listening(), left() + 78, body() + heroHeight + 3, 72);
            return;
        }
        int y = body() + heroHeight + 8;
        place("待播队列", () -> go(Page.QUEUE), listening(), left(), y, 78).setStyle(YzuiTheme.ButtonStyle.TEXT);
        place("添加歌曲", () -> go(Page.SEARCH), permits(MusicOperation.ADD), left() + inside() - 76, y, 76);
        queueRows(y + 25, false);
    }

    private boolean closingLyrics() {
        return !fullscreenLyrics && otherLayer != null;
    }

    private void toggleLyrics() {
        var state = NetMusicClient.state();
        if (!fullscreenLyrics && (state == null || state.track() == null)) return;
        fullscreenLyrics = !fullscreenLyrics;
        if (fullscreenLyrics) lines.clear();
        motion.finish();
        otherLayer = viewer.start(fullscreenLyrics, System.nanoTime()) ? pane : null;
        menu.setDragging(false);
        rebuild();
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
        form("移除队列歌曲", List.of("歌曲 ID（清空队列时留空）"),
                List.of(new MusicMenuForm.Submit("按 ID 移除", values -> send(Action.REMOVE_SONG,
                        Long.toString(positive(values.getFirst())), "")),
                        new MusicMenuForm.Submit("清空可移除歌曲", values -> confirm("移除可由你操作的待播歌曲？",
                                () -> send(Action.REMOVE_ALL, "", "")))));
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
        place("歌曲", () -> searchMode(false), true, left(), y, 38)
                .setStyle(searchArtists ? YzuiTheme.ButtonStyle.TEXT : YzuiTheme.ButtonStyle.FILLED);
        place("歌手", () -> searchMode(true), true, left() + 40, y, 38)
                .setStyle(searchArtists ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TEXT);
        EditBox query = searchBox = new YzuiSearchBox(font, left() + 84, y, inside() - 141, ROW_HEIGHT,
                Component.literal("关键词"));
        query.setHint(Component.literal(searchArtists ? "搜索歌手" : "搜索歌曲、歌手或专辑"));
        query.setMaxLength(128);
        query.setValue(searchDraft);
        query.setResponder(value -> searchDraft = value);
        query.active = listening();
        paneWidget(query);
        place("搜索", this::search, listening() && !searchBusy, left() + inside() - 51, y, 51)
                .setRippleKey(searchPress);
        buttons(y + ROW_STEP, button("单曲 ID", this::addSongById, permits(MusicOperation.ADD)),
                button("添加歌单", this::addPlaylist, permits(MusicOperation.ADD)),
                button("分享单曲", () -> share(0, false), listening()),
                button("分享歌单", () -> share(0, true), listening()));
        if (searchBusy) loading(y + ROW_STEP * 2);
        else if (searchArtists) listing(y + ROW_STEP * 2, artistRows(artistResults, 0),
                searched ? "没有找到匹配的歌手" : "输入歌手名查找歌手");
        else listing(y + ROW_STEP * 2, searchResults.stream().map(song -> songRow(song, "")).toList(),
                searched ? "没有找到匹配的歌曲" : "输入关键词查找歌曲");
    }

    private void searchMode(boolean artists) {
        if (searchArtists == artists) return;
        searchArtists = artists;
        searchRequest++;
        searchBusy = searched = false;
        artistResults = List.of();
        searchResults = List.of();
        listOffset = 0;
        feedback("", false);
        if (listening() && !searchDraft.isBlank()) search();
        else rebuild();
    }

    private List<Row> artistRows(List<MusicArtist> artists, long songId) {
        return artists.stream().map(artist -> new Row(artist.name(), List.of(button(artist.name(),
                () -> openArtist(artist, songId), listening())), null, "", artist)).toList();
    }

    /** 进入歌手页前保留列表、歌词层及上一级歌手，用于合唱歌曲之间的连续跳转。 */
    private void rememberOrigin() {
        if (origins.size() >= 16) origins.removeLast();
        origins.push(new Origin(page, listOffset, listPage, fullscreenLyrics, credits, artistTarget, profile));
        fullscreenLyrics = false;
        finishTransitions();
        menu.setDragging(false);
    }

    private void backFromArtist() {
        if (origins.isEmpty()) {
            go(Page.SEARCH);
            return;
        }
        Origin origin = origins.pop();
        artistRequest++;
        artistBusy = false;
        artistIssue = "";
        page = origin.page;
        if (page.tab() == Page.ADMIN && (view == null || !view.administrator())) page = Page.PLAY;
        if ((page == Page.ROOM_MANAGE || page == Page.ROOM_RULES) && !ownsSelected()) page = Page.ROOMS;
        listOffset = origin.offset;
        listPage = origin.listPage;
        credits = origin.credits;
        artistTarget = origin.target;
        profile = origin.profile;
        fullscreenLyrics = origin.lyrics;
        finishTransitions();
        if (page == Page.ARTIST && profile == null && listening()) loadArtist();
        else rebuild();
    }

    private void openArtist(MusicArtist artist, long songId) {
        if (!listening()) return;
        if (page == Page.ARTIST && profile != null && profile.artist().id() == artist.id() && !fullscreenLyrics) return;
        rememberOrigin();
        artistTarget = new ArtistTarget(artist, songId);
        page = Page.ARTIST;
        listOffset = 0;
        loadArtist();
    }

    private void loadArtist() {
        var target = artistTarget;
        int request = ++artistRequest;
        artistBusy = true;
        artistIssue = "";
        profile = null;
        feedback("", false);
        rebuild();
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.artistProfile(target.artist, target.songId, cookie),
                (result, issue) -> {
                    if (request != artistRequest || page != Page.ARTIST) return;
                    artistBusy = false;
                    profile = result;
                    artistIssue = issue == null ? "" : issue;
                    rebuild();
                });
    }

    private void creditsPage() {
        place("返回", this::backFromArtist, true, left(), body(), 26).setIcon(MdiIcon.BACK);
        pane.labels.add(new Label(Component.literal("演唱歌手 · " + credits.name()), body() + 26));
        listing(body() + 40, artistRows(MusicArtist.credits(credits), credits.id()), "没有歌手资料");
    }

    private void artistPage() {
        place("返回", this::backFromArtist, true, left(), body(), 26).setIcon(MdiIcon.BACK);
        if (artistBusy) {
            loading(body() + ROW_STEP);
        } else if (profile == null) {
            place("重试", this::loadArtist, listening(), left() + inside() - 56, body(), 56);
            listing(body() + ROW_STEP, List.of(), !listening() ? "请先开启收听" :
                    artistIssue.isBlank() ? "暂时无法读取歌手资料" : artistIssue);
        } else {
            pane.profile = profile;
            pane.profileHeight = Math.clamp(pane.listBottom() - body() - layout.rowStep()
                    - MusicMenuLayout.TRACK_HEADER_HEIGHT, 36, 76);
            var rows = new ArrayList<Row>();
            for (var track : profile.hits()) rows.add(songRow(track, Integer.toString(rows.size() + 1)));
            listing(body() + pane.profileHeight, rows, "暂无热门歌曲");
        }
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
        boolean cookie = !NetMusicClientConfig.cookie().isBlank();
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
                button("清除密钥", this::clearKey, listening() && key),
                button("最近额度", () -> feedback(ChkszMusicApi.status(), false), listening()));
    }

    private void favoritesPage() {
        boolean ready = listening() && !favoriteBusy;
        pane.count = Component.literal("第 " + favoritePage + " 组");
        footerButton("上一组", MdiIcon.CHEVRON_LEFT, left(), ready && favoritePage > 1,
                () -> loadFavorites(favoritePage - 1));
        // 组号与刷新图标作为整体居中。
        int refreshX = left() + (inside() - FOOTER_SLOT + font.width(pane.count)) / 2 + 4;
        footerButton("刷新", MdiIcon.REFRESH, refreshX, ready, () -> loadFavorites(favoritePage));
        footerButton("下一组", MdiIcon.CHEVRON_RIGHT, left() + inside() - FOOTER_ICON, ready && favoriteMore,
                () -> loadFavorites(favoritePage + 1));
        if (favoriteBusy) {
            loading(body());
            return;
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < favoriteResults.size(); i++) {
            rows.add(songRow(favoriteResults.get(i), Integer.toString(favoriteFirst + i)));
        }
        listing(body(), rows, "这一组没有歌曲");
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
        int previous = pending;
        send(action, target, "");
        if (pending == previous) return;
        detailRequest = pending;
        details = "";
        go(Page.DETAILS);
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
            if (pending != 0 && pending == detailRequest) loading(body());
            else label(body(), "暂无查询结果");
            return;
        }
        var lines = font.split(Component.literal(details), inside() - 6);
        int size = Math.max(1, (footer() - body() - 4) / 12);
        pageCount = Math.max(1, Math.ceilDiv(lines.size(), size));
        listPage = Math.clamp(listPage, 0, pageCount - 1);
        pane.details = lines.subList(listPage * size, Math.min(lines.size(), (listPage + 1) * size));
        pane.listY = body();
        if (pageCount <= 1) return;
        pane.count = Component.literal((listPage + 1) + " / " + pageCount);
        footerButton("上一页", MdiIcon.CHEVRON_LEFT, left(), listPage > 0, () -> { listPage--; rebuild(); });
        footerButton("下一页", MdiIcon.CHEVRON_RIGHT, left() + inside() - FOOTER_ICON, listPage + 1 < pageCount,
                () -> { listPage++; rebuild(); });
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
        feedback("", false);
        rebuild();
        String cookie = NetMusicClientConfig.cookie();
        if (searchArtists) {
            NetMusicClient.run(minecraft, () -> NeteaseMusicApi.searchArtists(query, cookie), (artists, issue) -> {
                if (request != searchRequest) return;
                artistResults = artists == null ? List.of() : artists;
                finishSearch(issue, artistResults.size() + " 位歌手");
            });
        } else {
            NetMusicClient.run(minecraft, () -> NeteaseMusicApi.search(query, cookie), (tracks, issue) -> {
                if (request != searchRequest) return;
                searchResults = tracks == null ? List.of() : tracks;
                finishSearch(issue, searchResults.size() + " 首歌曲");
            });
        }
    }

    private void finishSearch(String issue, String count) {
        searchBusy = false;
        if (page != Page.SEARCH) return;
        if (issue != null) {
            if (active(minecraft.gui.screen()) == this) ClientNotice.MUSIC.show(issue);
        } else feedback("找到 " + count, false);
        listPage = listOffset = 0;
        rebuild();
    }

    private void loadFavorites(int sourcePage) {
        String cookie = NetMusicClientConfig.cookie();
        if (cookie.isBlank()) {
            promptLogin(false);
            return;
        }
        if (favoriteBusy || sourcePage < 1) return;
        favoriteBusy = true;
        go(Page.FAVORITES);
        int request = ++favoriteRequest;
        feedback("", false);
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.favorites(sourcePage, cookie), (result, issue) -> {
            if (request != favoriteRequest) return;
            favoriteBusy = false;
            if (!cookie.equals(NetMusicClientConfig.cookie())) {
                favoriteResults = List.of();
                if (active(minecraft.gui.screen()) == this) rebuild();
                return;
            }
            if (issue != null) {
                if (active(minecraft.gui.screen()) == this) ClientNotice.MUSIC.show(issue);
                rebuild();
                return;
            }
            if (result == null) {
                favoriteResults = List.of();
                favoriteMore = false;
                feedback("网易云登录已失效", true);
                rebuild();
                if (active(minecraft.gui.screen()) == this && !fullscreenLyrics && page == Page.FAVORITES) promptLogin(true);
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
        if (accountBusy) return;
        accountBusy = true;
        feedback("", false);
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.account(cookie), (result, issue) -> {
            if (!cookie.equals(NetMusicClientConfig.cookie())) return;
            accountBusy = false;
            if (active(minecraft.gui.screen()) != this) return;
            if (issue != null) ClientNotice.MUSIC.show(issue);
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
        feedback("", false);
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
        form("跳转播放进度", List.of("秒数或分:秒"),
                List.of(new MusicMenuForm.Submit("从开头", values -> send(Action.SEEK_BEGIN, values.getFirst(), "")),
                        new MusicMenuForm.Submit("距结尾", values -> send(Action.SEEK_END, values.getFirst(), ""))));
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
        showPrompt(new ConfirmationDialog("绑定 ChKSz 密钥", new MusicKeyDialog(font, () -> {
            feedback("已将密钥保存到本机", false);
            rebuild();
        }), "保存到本机", "取消"));
    }

    private void clearKey() {
        showPrompt(new ConfirmationDialog("解除密钥绑定", new String[]{"确定删除本机保存的 ChKSz API 密钥？"},
                "解除绑定", "取消", () -> {
                    NetMusicClientConfig.setKey("");
                    feedback("已清除本机密钥", false);
                    rebuild();
                }, null));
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
        var picker = new MusicPlayerPicker(font, action, room, player -> {
            cancelPrompt();
            select.accept(player);
        });
        showPrompt(new ConfirmationDialog(title, picker, "搜索", "取消"));
    }

    void reply(PlayerPickerReply reply) {
        var dialog = menu.visibleDialog();
        if (dialog != null && dialog.body() instanceof MusicPlayerPicker picker) picker.reply(reply);
    }

    private static long positive(String value) {
        long id = Long.parseLong(value);
        if (id <= 0) throw new IllegalArgumentException("请输入正整数 ID 或序号");
        return id;
    }

    private void input(String title, Consumer<List<String>> apply, String... fields) {
        form(title, List.of(fields), List.of(new MusicMenuForm.Submit("确定", apply)));
    }

    private void form(String title, List<String> fields, List<MusicMenuForm.Submit> choices) {
        showPrompt(new ConfirmationDialog(title, new MusicMenuForm(font, fields, choices),
                choices.getFirst().label(), "取消"));
    }

    private void confirm(String question, Runnable accept) {
        showPrompt(new ConfirmationDialog("确认操作", new String[]{question}, "确定", "取消", accept, null));
    }

    private void label(int y, String content) { pane.labels.add(new Label(Component.literal(content), y)); }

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
        return paneWidget(control(label, action, active, x, y, w));
    }

    /** 固定控件和正文分别分组。退场的一层仅绘制，输入和旁白只注册当前页面。 */
    private <T extends AbstractWidget> T addWidget(T widget) {
        pageWidgets.add(widget);
        return widget;
    }

    private <T extends AbstractWidget> T fixed(T widget) {
        pane.fixed.add(widget);
        return addWidget(widget);
    }

    private <T extends AbstractWidget> T paneWidget(T widget) {
        pane.widgets.add(widget);
        return addWidget(widget);
    }

    private static TransparentButton control(String label, Runnable action, boolean active, int x, int y, int w) {
        Component text = Component.literal(label);
        var button = new TransparentButton(x, y, w, ROW_HEIGHT, text, action);
        button.setTooltip(Tooltip.create(text));
        button.active = active;
        return button;
    }

    private void loading(int y) {
        pane.listY = y;
        pane.loading = true;
    }

    private void listing(int y, List<Row> rows, String message) {
        pane.listY = y;
        pane.tableHeader = rows.stream().anyMatch(row -> row.track != null);
        int startY = y + (pane.tableHeader ? MusicMenuLayout.TRACK_HEADER_HEIGHT : 0);
        visibleRows = Math.max(0, (pane.listBottom() - startY) / layout.rowStep());
        if (rows.isEmpty()) {
            String hint = switch (page) {
                case PLAY, QUEUE -> listening() ? "从搜索中添加歌曲，或导入一张歌单" : "开启收听后即可添加和播放歌曲";
                case SEARCH -> searched ? "换个关键词再试试" : "输入歌曲名或歌手名，按 Enter 搜索";
                case FAVORITES -> "确认已登录网易云，也可以重新读取这一组";
                case ROOMS -> "创建房间，或用朋友提供的房间 ID 加入";
                case HISTORY -> "歌曲播放后会出现在这里";
                default -> "";
            };
            pane.empty = new Empty(y, message, hint);
            return;
        }
        if (visibleRows == 0) return;
        int maxOffset = Math.max(0, rows.size() - visibleRows);
        listOffset = Math.clamp(listOffset, 0, maxOffset);
        rowScroll.jump(listOffset);
        listRows = rows;
        pane.rowsTop = startY;
        pane.rowsBottom = startY + visibleRows * layout.rowStep();
        pane.maxScrollPixels = maxOffset * layout.rowStep();
        positionRows(false);
    }

    private void positionRows(boolean scrolling) {
        int step = layout.rowStep();
        int rowTotal = listRows.size();
        rowScroll.sample(rowTotal - visibleRows);
        int first = rowScroll.rowAt(0, step);
        pane.scrollPixels = rowScroll.pixels(step);
        int count = Math.min(rowTotal - first, visibleRows + (pane.scrollPixels % step == 0 ? 0 : 1));
        if (listOffset != first || pane.rows.size() != count) {
            listOffset = first;
            buildRowControls(count);
            if (scrolling) menu.refreshPageButtons(this);
        }
        for (var row : pane.rows) {
            int rowY = pane.rowsTop + row.index * step - pane.scrollPixels;
            for (var control : row.controls) {
                int offset = control instanceof MusicArtistLink
                        ? (step - font.lineHeight) / 2 + 5 : (step - ROW_HEIGHT) / 2;
                control.positionRow(rowY + offset);
            }
        }
    }

    private void buildRowControls(int count) {
        for (var row : pane.rows) pageWidgets.removeAll(row.controls);
        pane.rows.clear();
        for (int i = listOffset; i < listOffset + count; i++) {
            Row row = listRows.get(i);
            var controls = new ArrayList<YzuiScrollButton>();
            int used = 0;
            if (row.artist != null) {
                controls.add(addWidget(artistButton(row)));
                pane.rows.add(new PaintedRow(row, i, inside(), controls));
                continue;
            }
            for (int j = row.actions.size() - 1; j >= 0; j--) {
                Button button = row.actions.get(j);
                int buttonWidth = row.track != null ? 24 : Math.min(76, font.width(button.label) + 16);
                used += buttonWidth + 4;
                var label = Component.literal(button.label);
                var control = new YzuiScrollButton(left() + inside() - used + 4, pane.rowsTop, buttonWidth,
                        ROW_HEIGHT, label, button.action, pane.rowsTop, pane.rowsBottom);
                control.setTooltip(Tooltip.create(label));
                control.active = button.active;
                controls.add(addWidget(control));
                control.setStyle(YzuiTheme.ButtonStyle.TEXT);
                if (row.track != null) control.setIcon(switch (button.label) {
                    case "加入队列" -> MdiIcon.PLUS;
                    case "移除" -> MdiIcon.TRASH;
                    default -> MdiIcon.SHARE;
                });
            }
            int textWidth = inside() - used - 5;
            if (row.track != null) {
                int titleLeft = titleLeft(pane);
                artistLinks(row.track, left() + titleLeft, pane.rowsTop, textWidth - titleLeft - 41, false,
                        pane.rowsTop, pane.rowsBottom, link -> controls.add(addWidget(link)));
            }
            pane.rows.add(new PaintedRow(row, i, textWidth, controls));
        }
    }

    private YzuiScrollButton artistButton(Row row) {
        var artist = row.artist;
        var button = new YzuiScrollButton(left(), pane.rowsTop, inside(), ROW_HEIGHT,
                Component.literal(artist.name()), row.actions.getFirst().action, pane.rowsTop, pane.rowsBottom) {
            @Override protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
                boolean highlight = active && (isMouseOver(mx, my) || isFocused());
                int x = getX(), y = getY(), w = getWidth();
                if (highlight) RoundedRect.fillOrSquare(g, x, y, w, ROW_HEIGHT, 6,
                        YzuiTheme.alpha(YzuiTheme.primaryContainer(), .45f));
                portrait(g, artist, x + 4, y, ROW_HEIGHT);
                YzuiTheme.label(g, font, getMessage(), x + 32, y, w - 56,
                        highlight ? YzuiTheme.primary() : YzuiTheme.text(), false);
                YzuiTheme.label(g, font, Component.literal(artist.counts()), x + 32, y + 11, w - 56,
                        YzuiTheme.textMuted(), false);
                MdiIcon.CHEVRON_RIGHT.renderCentered(g, x + w - 20, y, 20, 20, YzuiTheme.textMuted());
            }
        };
        button.active = listening();
        button.setTooltip(Tooltip.create(Component.literal("查看歌手 · " + artist.name())));
        return button;
    }

    /** 歌手名独立参与键盘导航。放不下全部署名时保留一个可展开的入口。 */
    private void artistLinks(MusicTrack track, int x, int y, int available, boolean center, int top, int bottom,
            Consumer<MusicArtistLink> add) {
        if (available < 1) return;
        var artists = MusicArtist.credits(track);
        if (artists.isEmpty()) return;
        int gap = 8;
        int total = artists.stream().mapToInt(artist -> font.width(artist.name())).sum() + gap * (artists.size() - 1);
        if (center) x += Math.max(0, available - total) / 2;
        for (int i = 0; i < artists.size(); i++) {
            var artist = artists.get(i);
            int w = Math.max(1, font.width(artist.name()));
            boolean overflow = total > available && artists.size() > 1 && (w + gap + 18 > available || i == artists.size() - 1);
            if (overflow) {
                var more = new MusicArtistLink(x, y, available, top, bottom, i == 0 ? track.artists() : "…",
                        "查看全部歌手 · " + track.artists(), () -> {
                            rememberOrigin();
                            credits = track;
                            go(Page.CREDITS);
                        });
                more.active = listening();
                add.accept(more);
                break;
            }
            var link = new MusicArtistLink(x, y, Math.min(w, available), top, bottom, artist.name(),
                    "查看歌手 · " + artist.name(), () -> openArtist(artist, track.id()));
            link.active = listening();
            add.accept(link);
            x += w + gap;
            available -= w + gap;
            total -= w + gap;
        }
    }

    private void footerButton(String label, MdiIcon icon, int x, boolean active, Runnable action) {
        place(label, action, active, x, footer(), FOOTER_ICON).setIcon(icon).setStyle(YzuiTheme.ButtonStyle.TEXT);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double vertical) {
        if (closingLyrics()) return true;
        if (fullscreenLyrics) {
            if (vertical == 0 || otherLayer != null || !pane.lyrics.contains(x, y)) return false;
            int steps = Math.clamp((int) Math.round(Math.abs(vertical)), 1, 5);
            return lines.browse(vertical > 0 ? -steps : steps, System.nanoTime(), GuiAnimationController.isEnabled());
        }
        if (vertical == 0 || x < left() || x >= left() + inside()
                || y < pane.listY || y >= pane.listBottom()) return false;
        if (page == Page.DETAILS && pageCount > 1) {
            motion.finish();
            listPage = Math.clamp(listPage + (vertical > 0 ? -1 : 1), 0, pageCount - 1);
            rebuild();
            return true;
        }
        if (listRows.size() <= visibleRows) return false;
        motion.finish();
        rowScroll.rows(vertical, listRows.size() - visibleRows);
        positionRows(true);
        return true;
    }

    private TransparentButton iconButton(String caption, MdiIcon icon, Runnable run, boolean active, int x, int y, int size) {
        var button = new TransparentButton(x, y, size, size, Component.literal(caption), run)
                .setIcon(icon).setStyle(YzuiTheme.ButtonStyle.TEXT);
        button.active = active;
        return fixed(button);
    }

    /** 进度滑块和歌词点选都绑定到开启控件时的播放实例，防止迟到的输入影响另一首或另一间房。 */
    private record Playback(long trackId, long occurrence, long revision, String target) {
        boolean matches() {
            var state = NetMusicClient.state();
            return state != null && state.listening() && state.track() != null && state.track().id() == trackId
                    && state.occurrence() == occurrence && state.seekRevision() == revision && state.target().equals(target);
        }
    }

    private boolean canSeek() {
        return observedTrack != 0 && listening() && permits(MusicOperation.PROGRESS);
    }

    private void seekTo(Playback playback, long milliseconds) {
        if (!playback.matches() || !canSeek() || !view.target().equals(playback.target())) {
            feedback("歌曲、收听范围或权限已变化，请重新调整进度", true);
            return;
        }
        lines.follow();
        send(Action.SEEK_BEGIN, playback.target(), Long.toString(milliseconds / 1000), "");
    }

    /** 译文与纯歌词开关只作用于当前音乐菜单，不改变 HUD 或房间里其他人的显示。 */
    private void lyricControls() {
        lines.invalidateHits();
        pane.lyrics = LyricViewerLayout.fit(pane.layout, YzuiViewport.scale(menu),
                pureMotion.value(System.nanoTime(), GuiAnimationController.isEnabled()));
        iconButton("返回音乐菜单", MdiIcon.CHEVRON_DOWN, this::toggleLyrics, true, 10, 6, 26);
        pane.follow = fixed(control("回到当前行", lines::follow, true, 44, 9, 88))
                .setLeadingIcon(MdiIcon.TARGET).setStyle(YzuiTheme.ButtonStyle.TONAL);
        pane.follow.visible = false;
        int x = width - 36;
        iconButton("精确跳转", MdiIcon.of("timer-outline"), this::seek, canSeek(), x, 6, 26);
        if (pane.lyrics.canSplit()) {
            x -= 32;
            pane.pure = iconButton("纯歌词模式", MdiIcon.LYRICS, () -> {
                pureLyrics = !pureLyrics;
                pureMotion.to(pureLyrics ? 1 : 0, System.nanoTime(), GuiAnimationController.isEnabled());
                updateLyricActions();
            }, true, x, 6, 26);
        }
        pane.translation = iconButton("隐藏译文", MdiIcon.LYRICS, () -> {
            showTranslation = !showTranslation;
            translationMotion.to(showTranslation ? 1 : 0, System.nanoTime(), GuiAnimationController.isEnabled());
            updateLyricActions();
        }, false, x - 32, 6, 26);
        updateLyricActions();
    }

    /** 只换图标、提示和朗读文字，保留当前控件的焦点、按压及正在拖动的滑块。 */
    private void updateLyricActions() {
        if (pane.pure != null) {
            pane.pure.setMessage(Component.literal(pureLyrics ? "显示封面" : "纯歌词模式"));
            pane.pure.setIcon(MdiIcon.of(pureLyrics ? "view-column-outline" : "format-align-center"));
        }
        pane.translation.setMessage(Component.literal(showTranslation ? "隐藏译文" : "显示译文"));
        pane.translation.setIcon(MdiIcon.of(showTranslation ? "translate" : "translate-off"));
    }

    /** 封面使用真实按钮参与焦点和旁白，缺少封面贴图时仍可通过音符占位图打开歌词。 */
    private TransparentButton coverButton(MusicTrack track) {
        var layout = pane.layout;
        boolean returning = fullscreenLyrics;
        int size = layout.coverSize();
        var caption = Component.literal(returning ? "返回音乐菜单" : "查看全屏歌词");
        var button = new TransparentButton(layout.x() + 12, controlsY(layout, returning) + 5, size, size, caption, this::toggleLyrics) {
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
                int x = getX(), y = getY(), radius = Math.min(8, size / 4);
                // 开合歌词期间两层播放栏都跟随最新曲目，避免退场按钮重新请求上一首。
                var state = NetMusicClient.state();
                cover(g, state == null ? null : state.track(), x, y, size, false);
                if (active && (isMouseOver(mx, my) || isFocused())) {
                    RoundedRect.fillOrSquare(g, x, y, size, size, radius, 0x99000000);
                    (returning ? MdiIcon.CHEVRON_DOWN : MdiIcon.LYRICS).renderCentered(g, x, y, size, size, 0xFFFFFFFF);
                }
                YzuiRipple.draw(g, this, x, y, size, size, radius, radius, 0xFFFFFFFF, getAlpha());
            }
        };
        button.active = returning || track != null;
        if (button.active) button.setTooltip(Tooltip.create(caption));
        return button.setRippleKey(coverPress);
    }

    /** 全屏时波形横贯控制区上缘，普通菜单保持原有的底部进度栏。 */
    private static int controlsY(MusicMenuLayout layout, boolean lyrics) {
        return layout.playerY() + (lyrics ? layout.playerHeight() - 42 : 0);
    }

    private void playerControls() {
        var layout = pane.layout;
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int center = layout.x() + layout.width() / 2;
        int y = controlsY(layout, fullscreenLyrics);
        var playback = pane.playback;
        if (track != null) {
            if (fullscreenLyrics) {
                var area = pane.lyrics;
                if (area.canSplit()) {
                    artistLinks(track, area.coverX(), area.artistY(), area.coverSize(), false, 0, height,
                            link -> pane.albumArtists.add(addWidget(link)));
                }
                artistLinks(track, layout.x() + 50, y + 19, layout.width() / 2 - 104, false, 0, height,
                        link -> pane.playerArtists.add(addWidget(link)));
                positionArtists(pane);
            } else {
                artistLinks(track, layout.x() + 50, y + 19, layout.width() / 2 - 76, false, 0, height, this::fixed);
            }
        }
        if (fullscreenLyrics) {
            iconButton("从头播放", MdiIcon.of("replay"), () -> seekTo(playback, 0), canSeek(), center - 50, y + 6, 26);
        }
        iconButton(observedPlaying ? "暂停" : "播放", observedPlaying ? MdiIcon.PAUSE : MdiIcon.PLAY,
                () -> send(observedPlaying ? Action.PAUSE : Action.PLAY, "", ""),
                listening() && permits(observedPlaying ? MusicOperation.PAUSE : MusicOperation.PLAY),
                center - (fullscreenLyrics ? 17 : 14), y + (fullscreenLyrics ? 2 : 4), fullscreenLyrics ? 34 : 28)
                .setRippleKey(playPress).setStyle(YzuiTheme.ButtonStyle.FILLED);
        iconButton("下一首", MdiIcon.NEXT, () -> send(Action.NEXT, "", ""),
                listening() && permits(MusicOperation.NEXT), center + (fullscreenLyrics ? 24 : 19), y + (fullscreenLyrics ? 6 : 7), fullscreenLyrics ? 26 : 22);
        fixed(coverButton(track));
        iconButton("设置音量", MdiIcon.VOLUME, this::volume, true,
                layout.x() + layout.width() - 86, y + 7, 22);
        pane.volumeSlider = fixed(new Slider(Slider.Kind.VOLUME, layout.x() + layout.width() - 60, y + 11, 48,
                NetMusicClientConfig.volume() / 100.0, value -> "音量 " + Math.round(value * 100) + "%",
                value -> NetMusicClientConfig.setVolume((int) Math.round(value * 100))));
        int length = track == null ? 1 : track.durationMs();
        int sliderY = fullscreenLyrics ? layout.playerY() : y + layout.playerHeight() - 18;
        pane.progressSlider = fixed(new Slider(Slider.Kind.PROGRESS, layout.x() + 54,
                sliderY, layout.width() - 108, track == null ? 0 : (double) NetMusicClient.displayPosition() / length,
                value -> "播放进度 " + MusicTrack.formatTime((long) (value * length)) + " / " + MusicTrack.formatTime(length),
                value -> seekTo(playback, (long) (value * length))));
        pane.progressSlider.active = canSeek();
    }

    /** 歌词滑入时按实际位置命中，收起时屏蔽底下的菜单。点击正文可让翻页立即就位。 */
    @Override
    public @Nullable MouseButtonEvent prepareClick(MouseButtonEvent event) {
        if (closingLyrics()) return null;
        if (fullscreenLyrics && otherLayer != null) {
            double y = event.y() - viewer.frame().offset(height);
            if (y < 0 || y >= height) return null;
            event = new MouseButtonEvent(event.x(), y, event.buttonInfo());
        }
        if (fullscreenLyrics && pane.lyrics.contains(event.x(), event.y())) {
            if (otherLayer == null && event.button() == InputConstants.MOUSE_BUTTON_LEFT && canSeek()) {
                long time = lines.timeAt(event.y());
                if (time >= 0) seekTo(pane.playback, time);
            }
            return null;
        }
        if (motion.active() && event.x() >= window.left() && event.x() < window.right()
                && event.y() >= layout.pageTop() && event.y() < layout.pageBottom()) {
            motion.finish();
        }
        return event;
    }

    /** 搜索框处理提交，滚动列表支持键盘浏览当前组。 */
    @Override
    public boolean keyPressed(KeyEvent key, BooleanSupplier dispatch) {
        if (closingLyrics()) return true;
        if (motion.active() && !navigation.contains(menu.getFocused())) motion.finish();
        if (fullscreenLyrics && (key.key() == InputConstants.KEY_PAGEUP || key.key() == InputConstants.KEY_PAGEDOWN)) {
            lines.browse(key.key() == InputConstants.KEY_PAGEUP ? -3 : 3,
                    System.nanoTime(), GuiAnimationController.isEnabled());
            return true;
        }
        if (!fullscreenLyrics && listRows.size() > visibleRows
                && (key.key() == InputConstants.KEY_PAGEUP || key.key() == InputConstants.KEY_PAGEDOWN)) {
            motion.finish();
            rowScroll.by(key.key() == InputConstants.KEY_PAGEUP ? -visibleRows : visibleRows, listRows.size() - visibleRows);
            positionRows(true);
            return true;
        }
        if (!fullscreenLyrics && page == Page.SEARCH && (key.key() == InputConstants.KEY_RETURN || key.key() == InputConstants.KEY_NUMPADENTER)
                && menu.getFocused() instanceof EditBox && listening()) {
            search();
            return true;
        }
        Pane before = pane;
        boolean handled = dispatch.getAsBoolean();
        if (pane == before && motion.active() && !navigation.contains(menu.getFocused())) motion.finish();
        return handled;
    }

    /** 全屏时菜单的标题、版本和导航都属于下层，不再单独注册返回与关闭按钮。 */
    @Override
    public boolean fullscreen() { return fullscreenLyrics; }

    /** 开合动画中的菜单外框随底层缩放，落稳后由全屏歌词完全覆盖。 */
    @Override
    public boolean coversMenu() { return fullscreenLyrics || otherLayer != null; }

    /** 播放栏、导航和正文共用菜单的进出动画，歌词开合时将菜单外框一起缩放。 */
    @Override
    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, Runnable drawFrame) {
        long now = System.nanoTime();
        if (otherLayer != null && !viewer.update(now)) otherLayer = null;
        if (otherLayer != null) {
            Pane workspace = fullscreenLyrics ? otherLayer : pane;
            Pane lyrics = fullscreenLyrics ? pane : otherLayer;
            var frame = viewer.frame();
            int localY = (int) Math.floor(mouseY - frame.offset(height));
            frame.draw(graphics, width, height, () -> {
                drawFrame.run();
                renderLayer(graphics, workspace, false, -10000, -10000, partialTick, now);
            }, () -> renderLayer(graphics, lyrics, true, fullscreenLyrics ? mouseX : -10000, localY, partialTick, now));
        } else {
            if (fullscreenLyrics) graphics.fill(0, 0, width, height, YzuiTheme.palette().background());
            else drawFrame.run();
            renderLayer(graphics, pane, fullscreenLyrics, mouseX, mouseY, partialTick, now);
        }
    }

    private void renderLayer(GuiGraphicsExtractor g, Pane layer, boolean lyrics, int mx, int my, float tick, long now) {
        if (lyrics) renderLyrics(g, layer, mx, my, now);
        else renderWorkspace(g, layer, mx, my, tick);
        renderFeedback(g, layer.layout, mx, my);
        renderPlayer(g, layer, mx, my);
        for (var widget : layer.fixed) widget.extractRenderState(g, mx, my, tick);
    }

    private void renderWorkspace(GuiGraphicsExtractor graphics, Pane content, int mouseX, int mouseY, float partialTick) {
        // 页头右侧为收听范围、开关和关闭按钮，等待图形置于这些控件前。
        if (accountBusy && content.page == Page.ACCOUNT || NetMusicClient.adding()) {
            MusicMenuControls.loading(graphics, new MenuLayout(width, height).closeX() - HEADER_CONTROLS, 24, 28);
        }
        if (content == pane && !listRows.isEmpty() && rowScroll.moving()) positionRows(true);
        Pane leaving = motion.sample(System.nanoTime());
        if (leaving == null) {
            renderPane(graphics, content, mouseX, mouseY, partialTick);
        } else if (layout.horizontal()) {
            window.clip(graphics, layout.pageTop(), layout.pageBottom());
            try {
                window.draw(graphics, () -> {
                    motion.draw(graphics, true, 0, () -> renderPane(graphics, leaving, -10000, -10000, partialTick));
                    motion.draw(graphics, false, 0, () -> renderPane(graphics, content, -10000, -10000, partialTick));
                });
            } finally {
                graphics.disableScissor();
            }
        } else {
            window.drawVertical(graphics, layout.pageTop(), motion.offset(false, 0), () -> {
                motion.drawVertical(graphics, true, () -> renderPane(graphics, leaving, -10000, -10000, partialTick));
                motion.drawVertical(graphics, false, () -> renderPane(graphics, content, -10000, -10000, partialTick));
            });
        }
    }

    private void renderPane(GuiGraphicsExtractor g, Pane content, int mx, int my, float tick) {
        for (Label label : content.labels) YzuiTheme.label(g, font, label.text, left() + 3, label.y,
                inside() - 6, YzuiTheme.textMuted(), false);
        if (content.loading) {
            MusicMenuControls.loading(g, left(), (content.listY + content.listBottom()) / 2, inside());
        } else if (content.page == Page.PLAY) renderNowPlaying(g, content.heroHeight);
        if (content.profile != null) renderProfile(g, content, mx, my);
        renderRows(g, content, mx, my, tick);
        if (content.empty != null) renderEmpty(g, content.empty, content.listBottom());
        for (int i = 0; i < content.details.size(); i++)
            g.text(font, content.details.get(i), left() + 3, body() + i * 12, YzuiTheme.text(), false);
        if (content.count != null) {
            int slots = content.page == Page.FAVORITES ? 3 : 2;
            YzuiTheme.label(g, font, content.count, left() + FOOTER_SLOT, footer() + 6,
                    inside() - slots * FOOTER_SLOT, YzuiTheme.textMuted(), true);
        }
        for (var widget : content.widgets) widget.extractRenderState(g, mx, my, tick);
    }

    private void renderFeedback(GuiGraphicsExtractor graphics, MusicMenuLayout layout, int mouseX, int mouseY) {
        String note = feedback;
        if (note.isBlank() && view == null && !ClientPlayNetworking.canSend(Request.ID)) note = "当前服务器不支持音乐菜单";
        if (note.isBlank()) return;
        int y = layout.playerY() - 11;
        YzuiTheme.label(graphics, font, Component.literal(note.replace('\n', ' ')), layout.contentX() + 3, y,
                layout.contentWidth() - 6, error ? YzuiTheme.warning() : YzuiTheme.textMuted(), false);
        if (mouseX >= layout.contentX() && mouseX < layout.contentX() + layout.contentWidth() && mouseY >= y - 1 && mouseY < y + 10)
            graphics.setTooltipForNextFrame(font, Component.literal(note), mouseX, mouseY);
    }

    private void portrait(GuiGraphicsExtractor g, MusicArtist artist, int x, int y, int size) {
        var image = listening() && ClientExternalSettings.isYzuiEnabled() ? MusicCovers.portrait(artist) : null;
        float alpha = image == null ? 0 : image.opacity();
        if (alpha < 1) {
            RoundedRect.fillOrSquare(g, x, y, size, size, size / 2,
                    YzuiTheme.alpha(YzuiTheme.primaryContainer(), 1 - alpha));
            MdiIcon.ACCOUNT.renderCentered(g, x, y, size, size, YzuiTheme.alpha(YzuiTheme.primary(), 1 - alpha));
        }
        if (image != null) image.draw(g, x, y, size, size / 2, alpha);
    }

    private void renderProfile(GuiGraphicsExtractor g, Pane content, int mx, int my) {
        var artist = content.profile.artist();
        int size = content.profileHeight - 8;
        int x = left() + size + 40, y = body() + 2, w = inside() - size - 44;
        portrait(g, artist, left() + 31, y, size);
        YzuiTheme.label(g, font, Component.literal(artist.name()).withStyle(ChatFormatting.BOLD),
                x, y + 2, w, YzuiTheme.text(), false);
        YzuiTheme.label(g, font, Component.literal(artist.counts()), x, y + 16, w, YzuiTheme.primary(), false);
        String description = content.profile.description();
        if (!description.isBlank()) {
            YzuiTheme.wrapped(g, font, Component.literal(description), x, y + 31, w,
                    Math.max(0, (size - 30) / 11), YzuiTheme.textMuted());
            if (mx >= x && mx < x + w && my >= y && my < y + size)
                g.setTooltipForNextFrame(font, Component.literal(description), mx, my);
        }
    }

    private int rowArtSize(Pane content) {
        return content.tableHeader && ClientExternalSettings.isYzuiEnabled() ? layout.rowStep() - 6 : 0;
    }

    private int titleLeft(Pane content) {
        int size = rowArtSize(content);
        return (content.page == Page.SEARCH ? 4 : 27) + (size > 0 ? size + 6 : 0);
    }

    private void renderRows(GuiGraphicsExtractor g, Pane content, int mx, int my, float tick) {
        if (content.rows.isEmpty()) return;
        int artSize = rowArtSize(content), titleLeft = titleLeft(content);
        if (content.tableHeader) {
            YzuiTheme.label(g, font, Component.literal(content.page == Page.ARTIST ? "热门歌曲 / 歌手" : "歌曲 / 歌手"),
                    left() + titleLeft, content.listY,
                    inside() - titleLeft - 76, YzuiTheme.textMuted(), false);
        }
        g.enableScissor(left(), content.rowsTop, left() + inside(), content.rowsBottom);
        try {
            Runnable rows = () -> {
                for (PaintedRow painted : content.rows) {
                    if (painted.row.artist == null) renderRow(g, content, painted, artSize, titleLeft, mx, my);
                    for (var button : painted.controls) button.extractRenderState(g, mx, my, tick);
                }
            };
            // 切页时整个正文已有渐隐层，不能在里面再合成一次歌曲列表。
            if (content.tableHeader && !motion.active())
                YzuiPageWindow.drawList(g, 0, content.rowsBottom - content.rowsTop, content.scrollPixels,
                        content.maxScrollPixels, rows);
            else rows.run();
        } finally {
            g.disableScissor();
        }
    }

    private void renderRow(GuiGraphicsExtractor g, Pane content, PaintedRow painted, int artSize, int titleLeft, int mx, int my) {
        Row row = painted.row;
        int y = content.rowsTop + painted.index * layout.rowStep() - content.scrollPixels;
        int middle = y + (layout.rowStep() - font.lineHeight) / 2;
        boolean hover = mx >= left() && mx < left() + inside() && my >= content.rowsTop && my < content.rowsBottom
                && my >= y && my < y + layout.rowStep();
        if (hover) RoundedRect.fillOrSquare(g, left(), y, inside(), layout.rowStep() - 1, 6,
                YzuiTheme.alpha(YzuiTheme.primaryContainer(), 0.3f));
        if (row.track == null) {
            YzuiTheme.label(g, font, Component.literal(row.label), left() + 8, middle,
                    painted.textWidth - 8, YzuiTheme.text(), false);
        } else {
            MusicTrack song = row.track;
            int titleX = left() + titleLeft;
            int titleWidth = Math.max(1, painted.textWidth - titleLeft - 41);
            int artY = y + 3;
            // 滚动和翻页时，只为仍在正文视口内的封面发起请求。
            int artX = titleX - artSize - 6;
            float offset = motion.offset(content != pane, 0);
            float visibleX = artX + (layout.horizontal() ? offset : 0);
            float visibleY = artY + (layout.horizontal() ? 0 : offset);
            if (artSize > 0 && artY < content.rowsBottom && artY + artSize > content.rowsTop
                    && visibleX < window.right() && visibleX + artSize > window.left()
                    && visibleY < layout.pageBottom() && visibleY + artSize > layout.pageTop()) {
                cover(g, song, artX, artY, artSize, false);
            }
            if (!row.number.isEmpty())
                YzuiTheme.label(g, font, Component.literal(row.number), left() + 4, middle, 21, YzuiTheme.textMuted(), true);
            YzuiTheme.label(g, font, Component.literal(song.name()), titleX, middle - 6, titleWidth, YzuiTheme.text(), false);
            YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(song.durationMs())),
                    left() + painted.textWidth - 38, middle, 36, YzuiTheme.textMuted(), true);
        }
        g.fill(left() + 4, y + layout.rowStep() - 1, left() + inside() - 4, y + layout.rowStep(),
                YzuiTheme.alpha(YzuiTheme.outlineVariant(), 0.2f));
        if (hover && mx < left() + painted.textWidth && (row.track == null || my < middle + 5))
            g.setTooltipForNextFrame(font, Component.literal(row.label), mx, my);
    }

    private void renderEmpty(GuiGraphicsExtractor g, Empty empty, int bottom) {
        int available = bottom - empty.y;
        int y = empty.y + Math.max(2, (available - 32) / 3);
        YzuiTheme.label(g, font, Component.literal(empty.title), left() + 8, y, inside() - 16, YzuiTheme.text(), true);
        if (available > 34) YzuiTheme.wrapped(g, font, Component.literal(empty.hint), left() + 16, y + 16,
                inside() - 32, 2, YzuiTheme.textMuted());
    }

    /** 大封面独立等待高清图。小尺寸只显示音符，避免列表同时播放多组加载动画。 */
    private void cover(GuiGraphicsExtractor g, MusicTrack track, int x, int y, int size, boolean large) {
        int radius = Math.min(8, size / 4);
        var state = NetMusicClient.state();
        MusicCovers.Cover cover = null;
        if (track != null && state != null && state.listening()) {
            cover = large ? MusicCovers.large(track.id()) : MusicCovers.thumbnail(track.id());
            if (large && cover.failed()) cover = MusicCovers.thumbnail(track.id());
        }
        float alpha = cover == null ? 0 : cover.opacity();
        if (alpha < 1) {
            RoundedRect.fillOrSquare(g, x, y, size, size, radius,
                    YzuiTheme.alpha(YzuiTheme.primaryContainer(), .45f * (1 - alpha)));
            if (size > layout.coverSize() && cover != null && cover.loading()) {
                YzuiLoadingIndicator.draw(g, x + size / 2, y + size / 2, YzuiTheme.pageAccent());
            } else if (cover == null || cover.failed() || size <= layout.coverSize()) {
                MdiIcon.NOTE.renderCentered(g, x, y, size, size, YzuiTheme.alpha(YzuiTheme.primary(), 1 - alpha));
            }
        }
        if (cover != null) cover.draw(g, x, y, size, radius, alpha);
    }

    private void renderNowPlaying(GuiGraphicsExtractor g, int heroHeight) {
        int playY = body();
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int size = Math.min(96, heroHeight - 4);
        cover(g, track, left(), playY, size, false);
        int x = left() + size + 14;
        int extent = inside() - size - 14;
        YzuiTheme.label(g, font, Component.literal(track == null ? "准备好，听点音乐" : track.name())
                .withStyle(ChatFormatting.BOLD), x, playY + 4, extent, YzuiTheme.text(), false);
        if (track == null) YzuiTheme.label(g, font, Component.literal("从搜索中添加你想听的歌曲"),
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

    /** 专辑和底栏的署名分别参与淡出和淡入，移动期间不暴露未变换的点击区域。 */
    private void positionArtists(Pane layer) {
        float pure = layer.lyrics.alignment();
        for (var link : layer.albumArtists) {
            link.visible = layer.lyrics.coverProgress() < 1;
            link.active = listening() && pure == 0;
        }
        for (var link : layer.playerArtists) {
            link.visible = pure > 0.5f;
            link.active = listening() && pure == 1;
        }
    }

    private void renderAlbum(GuiGraphicsExtractor g, Pane layer, MusicTrack track, int mx, int my) {
        var area = layer.lyrics;
        float amount = area.coverProgress();
        if (amount >= 1) return;
        float shrink = area.coverShrink();
        float dx = shrink * area.coverX() - amount * area.coverTravel();
        LyricViewerMotion.group(g, 1 - amount, dx, shrink * area.centerY(), 1 - shrink, () -> {
            int x = area.coverX(), y = area.coverY(), size = area.coverSize();
            for (int n = 1; n <= 4; n++) {
                int spread = 2 * n;
                RoundedRect.fillOrSquare(g, x - spread, y + 5 - spread, size + spread * 2, size + spread * 2,
                        8 + spread, YzuiTheme.alpha(0xFF09141E, 0.04f));
            }
            cover(g, track, x, y, size, ClientExternalSettings.isYzuiEnabled());
            g.pose().pushMatrix();
            try {
                g.pose().translate(x, area.titleY());
                g.pose().scale(area.titleScale(), area.titleScale());
                YzuiTheme.label(g, font, Component.literal(track.name()).withStyle(ChatFormatting.BOLD),
                        0, 0, (int) (size / area.titleScale()), YzuiTheme.text(), false);
            } finally {
                g.pose().popMatrix();
            }
            for (var link : layer.albumArtists) link.extractRenderState(g, mx, my, 0);
            if (amount == 0 && mx >= x && mx < x + size && my >= area.titleY() && my < area.artistY()) {
                g.setTooltipForNextFrame(font, Component.literal(track.description()), mx, my);
            }
        });
    }

    /** 参考 SPlayer 的 FullPlayer，封面、歌词和署名共享同一帧的模式切换进度。 */
    private void renderLyrics(GuiGraphicsExtractor g, Pane layer, int mx, int my, long now) {
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        boolean animated = GuiAnimationController.isEnabled();
        float pure = Math.clamp(pureMotion.value(now, animated), 0f, 1f);
        float translation = Math.clamp(translationMotion.value(now, animated), 0f, 1f);
        if (layer.lyrics.canSplit() && layer.lyrics.alignment() != pure) {
            layer.lyrics = LyricViewerLayout.fit(layer.layout, YzuiViewport.scale(menu), pure);
            positionArtists(layer);
        }
        var area = layer.lyrics;
        backdrop.draw(g, width, height, track == null ? null : MusicCovers.colors(track.id()),
                state != null && state.playing(), animated, now);
        if (track != null && !area.centered()) renderAlbum(g, layer, track, mx, my);
        var presentation = track == null ? null : MusicHudPresentation.forTrack(track.id());
        layer.follow.visible = false;
        layer.translation.active = false;
        if (track != null && (presentation == null || !presentation.lyricsReady())) {
            lines.clear();
            MusicMenuControls.loading(g, area.left(), area.centerY(), area.width());
            return;
        }
        if (track == null || presentation.lyrics().cues().isEmpty()) {
            lines.clear();
            String message = track == null ? "播放一首歌曲，歌词会显示在这里" : "这首歌曲暂无歌词";
            MdiIcon.NOTE.renderCentered(g, area.left() + area.width() / 2 - 16, area.centerY() - 34, 32, 32,
                    YzuiTheme.primary());
            YzuiTheme.label(g, font, Component.literal(message), area.left(), area.centerY() + 5,
                    area.width(), YzuiTheme.textMuted(), true);
            return;
        }
        var timeline = presentation.lyrics();
        lines.draw(g, font, area, timeline, NetMusicClient.displayPosition(), track.durationMs(),
                translation, animated, now, mx, my, canSeek());
        layer.follow.visible = lines.browsing();
        layer.translation.active = lines.hasTranslation();
    }

    private void renderPlayer(GuiGraphicsExtractor g, Pane layer, int mx, int my) {
        var layout = layer.layout;
        var progressSlider = layer.progressSlider;
        var volumeSlider = layer.volumeSlider;
        var state = NetMusicClient.state();
        var track = state == null ? null : state.track();
        int x = layout.x(), y = controlsY(layout, layer.lyrics != null);
        int textX = x + 50, textWidth = layout.width() / 2 - (layer.lyrics != null ? 104 : 76);
        if (track == null) {
            YzuiTheme.label(g, font, Component.literal("暂无歌曲"), textX, y + 7, textWidth, YzuiTheme.text(), false);
            YzuiTheme.label(g, font, Component.literal("添加一首，开始收听"),
                    textX, y + 20, textWidth, YzuiTheme.textMuted(), false);
        } else if (layer.lyrics == null) {
            YzuiTheme.label(g, font, Component.literal(track.name()), textX, y + 7, textWidth, YzuiTheme.text(), false);
        } else {
            float pure = layer.lyrics.alignment();
            float scope = Math.max(0, 1 - 2 * pure);
            float song = Math.max(0, 2 * pure - 1);
            if (scope > 0) {
                YzuiTheme.label(g, font, Component.literal(scopeLabel()), textX, y + 7, textWidth,
                        YzuiTheme.alpha(YzuiTheme.text(), scope), false);
                YzuiTheme.label(g, font, Component.literal(state.playing() ? "播放中" : "已暂停"), textX, y + 20,
                        textWidth, YzuiTheme.alpha(YzuiTheme.textMuted(), scope), false);
            }
            LyricViewerMotion.group(g, song, 0, (1 - song) * 5, 1, () -> {
                YzuiTheme.label(g, font, Component.literal(track.name()), textX, y + 7, textWidth, YzuiTheme.text(), false);
                for (var link : layer.playerArtists) link.extractRenderState(g, mx, my, 0);
            });
        }
        if (track != null && mx >= textX && mx < textX + textWidth && my >= y + 4 && my < y + 19)
            g.setTooltipForNextFrame(font, Component.literal(track.description()), mx, my);
        long position = track == null ? 0 : NetMusicClient.displayPosition();
        if (progressSlider != null) {
            progressSlider.sync(track == null ? 0 : (double) position / track.durationMs());
            if (progressSlider.dragging() && track != null) position = (long) (progressSlider.position() * track.durationMs());
        }
        if (volumeSlider != null) volumeSlider.sync(NetMusicClientConfig.volume() / 100.0);
        int timingY = layer.lyrics != null ? layout.playerY() + 3 : y + layout.playerHeight() - 15;
        YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(position)), x + 12, timingY, 38, YzuiTheme.textMuted(), true);
        YzuiTheme.label(g, font, Component.literal(MusicTrack.formatTime(track == null ? 0 : track.durationMs())),
                x + layout.width() - 50, timingY, 38, YzuiTheme.textMuted(), true);
    }
}
