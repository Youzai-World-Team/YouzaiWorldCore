package top.csituka.youzaiworldcore.client.screen.map;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.map.MapClient;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.network.MapSessionPayload;
import top.csituka.youzaiworldcore.network.MapActionPayload;
import top.csituka.youzaiworldcore.network.MapSocialPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 玩家位置共享管理：独立分页、共享范围选择、在线玩家选择器及服务端确认。 */
final class MapPlayersPanel extends MapOverlayPanel {
    private enum Tab {
        VISIBLE("players_visible", "players_visible_hint"), ALLOWED("players_allowed", "players_allowed_hint"),
        INCOMING("players_incoming", "players_incoming_hint"), BLOCKED("players_blocked", "players_blocked_hint");

        final String label, description;

        Tab(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    private record Row(UUID id, int y, MapClient.Radar location) {
    }

    private record Pending(MapSocialPayload.Action action, long started) {
    }

    private static final UUID SELF = new UUID(0, 0);
    private final Map<UUID, String> names = new HashMap<>();
    @SuppressWarnings("null")
    private final Map<Tab, TransparentButton> tabs = new EnumMap<>(Tab.class);
    @SuppressWarnings("null")
    private final Map<Tab, Integer> totals = new EnumMap<>(Tab.class);
    private final Map<String, TransparentButton> rowWidgets = new LinkedHashMap<>();
    private final List<TransparentButton> mutations = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    /** 子页和列表共用请求、冷却与提示，切换页面不再发起一次查询。 */
    private static final class Sharing {
        MapSocialPayload state;
        Pending pending;
        boolean refreshRequested, sharingPending, noticeFailure;
        int ticks, lastSendTick = -5;
        Component notice = Component.empty();
        long noticeUntil;
    }

    private final Sharing sharing;
    private final MapSocialPayload.Action picker;
    private final boolean choosingMode;
    private Tab tab = Tab.VISIBLE;
    private boolean compact, dirty, focusSearch;
    private String query = "";
    private int page, pages = 1, count, capacity, listTop, listBottom, rowHeight, footer, searchY;
    private EditBox search;
    private TransparentButton scope, previous, next;
    private CheckboxButton sharingSwitch;

    MapPlayersPanel(YzWorldMapScreen owner) {
        super(owner, "players_title", MdiIcon.PLAYERS, WIDE);
        sharing = new Sharing();
        picker = null;
        choosingMode = false;
        sharing.state = MapClient.social();
        fetch();
        DebugLogger.CLIENT.debug("MapPlayers", "打开玩家位置共享管理面板");
    }

    @SuppressWarnings("null")
    private boolean available() {
        var session = MapClient.session();
        return Minecraft.getInstance().getConnection() != null && session != null
                && session.allows(MapSessionPayload.RADAR)
                && ClientPlayNetworking.canSend(MapSocialPayload.ID);
    }

    // 服务端限制两次操作至少间隔 4 tick；按钮短暂冷却，已点击的操作立即发出，不依赖面板继续打开。
    private boolean editable() {
        return available() && sharing.state != null && sharing.pending == null && !sharing.sharingPending && sharing.ticks - sharing.lastSendTick >= 5;
    }

    private void fetch() {
        if (!available())
            return;
        MapClient.social(MapSocialPayload.Action.FETCH, SELF, false);
        sharing.lastSendTick = sharing.ticks;
        sharing.refreshRequested = false;
    }

    private MapPlayersPanel(MapPlayersPanel parent, MapSocialPayload.Action action) {
        super(parent.owner, "players_title", MdiIcon.PLAYERS, action == null ? WIDE : 320);
        sharing = parent.sharing;
        picker = action;
        choosingMode = action == null;
        focusSearch = action != null;
    }

    @Override void onReturned() { refreshRows(); }

    @SuppressWarnings("null")
    @Override
    protected void init() {
        boolean restoreSearchFocus = search != null && getFocused() == search;
        super.init();
        compact = panelHeight < 340;
        rowWidgets.clear();
        rows.clear();
        mutations.clear();
        tabs.clear();
        search = null;
        scope = null;
        sharingSwitch = null;
        previous = null;
        next = null;
        footer = panelY + panelHeight - 32;
        if (choosingMode) {
            buildModes();
            refreshEnabled();
            return;
        }
        int y = panelY + (compact ? 36 : 48);
        if (picker == null) {
            int half = (panelWidth - 30) / 2;
            sharingSwitch = addRenderableWidget(new CheckboxButton(panelX + 12, y, half, 22, sharingLabel(),
                    sharing.state != null && sharing.state.positionShared(), this::toggleSharing).setControlled(true));
            sharingSwitch.setTooltip(Tooltip.create(MapTexts.text("position_sharing_hint")));
            scope = button(panelX + 18 + half, y, half, scopeLabel(),
                    () -> openChild(new MapPlayersPanel(this, null)));
            scope.setTextLeftAligned(true);
            scope.setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
            scope.setTooltip(Tooltip.create(MapTexts.text("players_scope")));
            y += 28;
            int cell = (panelWidth - 36) / 4;
            for (var value : Tab.values()) {
                var control = addRenderableWidget(
                        new TransparentButton(panelX + 12 + value.ordinal() * (cell + 4), y, cell, 32,
                                MapTexts.text(value.label), () -> {
                                    tab = value;
                                    page = 0;
                                    refreshRows();
                                }) {
                            @SuppressWarnings("null")
                            @Override
                            protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my,
                                    float delta) {
                                var style = value == tab ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL;
                                YzuiRipple.button(g, this, getX(), getY(), getWidth(), getHeight(),
                                        isMouseOver(mx, my) ? 1 : 0, isFocused(), true, 1, style);
                                int color = YzuiTheme.buttonText(style, true);
                                YzuiTheme.label(g, font, MapTexts.text(value.label), getX() + 3, getY() + 5,
                                        getWidth() - 6, color, true);
                                YzuiTheme.label(g, font,
                                        Component.literal(Integer.toString(totals.getOrDefault(value, 0))), getX() + 3,
                                        getY() + 19, getWidth() - 6, color, true);
                            }
                        });
                tabs.put(value, control);
            }
            y += 40;
        } else {
            y += 26;
        }
        searchY = y;
        // 切换分页时仅刷新列表，因此保留统一的添加入口并动态更新其行为。
        int actionWidth = picker == null ? 74 : 0;
        search = field(panelX + 12, y, panelWidth - 24 - (actionWidth == 0 ? 0 : actionWidth + 6), "players_search",
                query, 64, value -> {
                    query = value;
                    page = 0;
                    dirty = true;
                });
        search.setHint(MapTexts.text("players_search"));
        if (picker == null) {
            var add = button(panelX + panelWidth - 12 - actionWidth, y - 1, actionWidth, MapTexts.text("share_add"),
                    () -> {
                        var selected = switch (tab) {
                            case VISIBLE -> MapSocialPayload.Action.REQUEST;
                            case ALLOWED -> MapSocialPayload.Action.ALLOW;
                            case BLOCKED -> MapSocialPayload.Action.BLOCK;
                            case INCOMING -> null;
                        };
                        if (selected != null) openChild(new MapPlayersPanel(this, selected));
                    });
            rowWidgets.put("add", add);
        }
        listTop = searchY + (compact ? 28 : 48);
        rowHeight = compact ? 52 : 62;
        previous = button(panelX + 12, footer, 24, MapTexts.text("previous"), () -> {
            page--;
            refreshRows();
        }).setIcon(MdiIcon.CHEVRON_LEFT);
        next = button(panelX + panelWidth - 36, footer, 24, MapTexts.text("next"), () -> {
            page++;
            refreshRows();
        }).setIcon(MdiIcon.CHEVRON_RIGHT);
        previous.setTooltip(Tooltip.create(MapTexts.text("previous")));
        next.setTooltip(Tooltip.create(MapTexts.text("next")));
        refreshRows();
        if (restoreSearchFocus)
            setFocused(search);
    }

    private Component sectionHint() {
        return MapTexts.text(picker != null ? "players_pick_hint" : switch (tab) {
            case VISIBLE -> "players_visible_hint";
            case ALLOWED -> sharing.state != null && sharing.state.blacklist() ? "players_all_hint" : "players_allowed_hint";
            case INCOMING -> "players_incoming_hint";
            case BLOCKED -> "players_blocked_hint";
        });
    }

    private Component sharingLabel() {
        return MapTexts.text("setting_value", MapTexts.text("position_sharing"),
                MapTexts.text(sharing.sharingPending ? "players_pending"
                        : sharing.state == null ? "players_loading" : sharing.state.positionShared() ? "on" : "off"));
    }

    private void toggleSharing() {
        if (!editable())
            return;
        var player = Minecraft.getInstance().player;
        if (player == null)
            return;
        boolean show = !sharing.state.positionShared();
        sharing.sharingPending = MapClient.send(
                show ? MapActionPayload.Action.SHOW_POSITION : MapActionPayload.Action.HIDE_POSITION,
                MapClient.newPoint(MapClient.dimension(), player.getBlockX(), player.getBlockY(), player.getBlockZ()),
                (success, key) -> {
                    sharing.sharingPending = false;
                    sharing.state = MapClient.social();
                    if (!success)
                        sharing.refreshRequested = true;
                    showNotice(success ? "players_saved" : key, !success);
                    refreshEnabled();
                });
        if (sharing.sharingPending) {
            sharing.lastSendTick = sharing.ticks;
            showNotice("players_pending", false);
        } else
            showNotice("players_denied", true);
        refreshEnabled();
        DebugLogger.CLIENT.debug("MapPlayers", "提交位置共享总开关：{}", show);
    }

    private Component scopeLabel() {
        String key = !available() ? "players_unavailable"
                : sharing.state == null ? "players_loading" : sharing.state.blacklist() ? "players_scope_all" : "players_scope_list";
        return MapTexts.text(key);
    }

    @SuppressWarnings("null")
    private void buildModes() {
        int y = panelY + 58;
        for (boolean blacklist : new boolean[] { false, true }) {
            String key = blacklist ? "players_scope_all" : "players_scope_list";
            var option = button(panelX + 12, y, panelWidth - 24, MapTexts.text(key),
                    () -> submit(MapSocialPayload.Action.MODE, SELF, blacklist));
            option.setTextLeftAligned(true);
            option.setTextInsets(12, 12);
            option.setHeight(28);
            if (sharing.state != null && sharing.state.blacklist() == blacklist)
                option.setStyle(YzuiTheme.ButtonStyle.FILLED);
            option.setTooltip(Tooltip.create(MapTexts.text(key + "_hint")));
            mutations.add(option);
            y += compact ? 66 : 82;
        }
        button(panelX + 12, footer, panelWidth - 24, MapTexts.text("players_back"), this::goBack);
    }

    private String name(UUID id) {
        var connection = Minecraft.getInstance().getConnection();
        @SuppressWarnings("null")
        var info = connection == null ? null : connection.getPlayerInfo(id);
        if (info != null)
            names.put(id, info.getProfile().name());
        return names.getOrDefault(id, id.toString());
    }

    @SuppressWarnings("null")
    private boolean online(UUID id) {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.getPlayerInfo(id) != null;
    }

    private List<UUID> ids(Tab value, Map<UUID, MapClient.Radar> locations) {
        return switch (value) {
            case VISIBLE -> List.copyOf(locations.keySet());
            case ALLOWED -> sharing.state == null ? List.of() : sharing.state.allowed();
            case INCOMING -> sharing.state == null ? List.of() : sharing.state.incoming();
            case BLOCKED -> sharing.state == null ? List.of() : sharing.state.blocked();
        };
    }

    @SuppressWarnings("null")
    private void refreshRows() {
        dirty = false;
        if (choosingMode || search == null)
            return;
        @SuppressWarnings("null")
        String focused = rowWidgets.entrySet().stream().filter(e -> e.getValue() == getFocused()).map(Map.Entry::getKey)
                .findFirst().orElse(null);
        var add = rowWidgets.remove("add");
        rowWidgets.values().forEach(this::removeWidget);
        rowWidgets.clear();
        rows.clear();
        mutations.clear();
        if (add != null)
            rowWidgets.put("add", add);
        var locations = new LinkedHashMap<UUID, MapClient.Radar>();
        MapClient.visiblePlayers().forEach(player -> {
            locations.put(player.id(), player);
            names.put(player.id(), player.name());
        });
        for (var value : Tab.values())
            if (tabs.containsKey(value)) {
                var control = tabs.get(value);
                totals.put(value, available() ? ids(value, locations).size() : 0);
                control.setMessage(MapTexts.text(value.label).copy().append(" · " + totals.get(value)));
                control.setTooltip(Tooltip.create(MapTexts.text(value.label).copy().append(" · " + totals.get(value))
                        .append("\n").append(MapTexts.text(value.description))));
            }
        if (scope != null)
            scope.setMessage(scopeLabel());
        if (sharingSwitch != null)
            sharingSwitch.setMessage(sharingLabel());
        search.setTooltip(Tooltip.create(sectionHint()));
        if (add != null) {
            String key = switch (tab) {
                case VISIBLE -> "share_request";
                case ALLOWED -> "share_add";
                case BLOCKED -> "share_block";
                case INCOMING -> "share_accept";
            };
            add.setMessage(MapTexts.text(key));
            add.setTooltip(Tooltip.create(MapTexts.text(key)));
            add.visible = tab != Tab.INCOMING;
            add.active = editable() && add.visible;
            search.setWidth(panelWidth - 24 - (add.visible ? 80 : 0));
        }
        var entries = new ArrayList<UUID>();
        if (picker != null) {
            var client = Minecraft.getInstance();
            if (client.getConnection() != null)
                for (var info : client.getConnection().getOnlinePlayers()) {
                    UUID id = info.getProfile().id();
                    if (client.player != null && id.equals(client.player.getUUID()))
                        continue;
                    if (sharing.state != null && (picker == MapSocialPayload.Action.ALLOW && sharing.state.allowed().contains(id)
                            || picker == MapSocialPayload.Action.BLOCK && sharing.state.blocked().contains(id)))
                        continue;
                    if (picker == MapSocialPayload.Action.REQUEST && locations.containsKey(id))
                        continue;
                    entries.add(id);
                }
        } else
            entries.addAll(ids(tab, locations));
        String filter = query.strip().toLowerCase(Locale.ROOT);
        entries.removeIf(id -> !name(id).toLowerCase(Locale.ROOT).contains(filter) && !id.toString().contains(filter));
        entries.sort(Comparator.comparing((UUID id) -> !online(id))
                .thenComparing(this::name, String.CASE_INSENSITIVE_ORDER).thenComparing(UUID::toString));
        if (!available())
            entries.clear();
        count = entries.size();
        listBottom = footer - 6;
        capacity = Math.max(0, (listBottom - listTop) / rowHeight);
        pages = Math.max(1, Math.ceilDiv(count, Math.max(1, capacity)));
        page = Math.clamp(page, 0, pages - 1);
        previous.active = capacity > 0 && page > 0;
        next.active = capacity > 0 && page + 1 < pages;
        for (int i = 0; i < capacity && page * capacity + i < count; i++)
            buildRow(entries.get(page * capacity + i), listTop + i * rowHeight, locations);
        if (focused != null && rowWidgets.containsKey(focused))
            setFocused(rowWidgets.get(focused));
        refreshEnabled();
    }

    @SuppressWarnings("null")
    private void buildRow(UUID id, int y, Map<UUID, MapClient.Radar> locations) {
        var target = locations.get(id);
        rows.add(new Row(id, y, target));
        @SuppressWarnings("null")
        var player = new TransparentButton(panelX + 12, y, panelWidth - 24, 26, Component.literal(name(id)), () -> {
            if (picker != null)
                submit(picker, id, false);
            else if (tab == Tab.VISIBLE)
                locate(id, false);
        }) {
            @Override
            protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
                YzuiRipple.button(g, this, getX(), getY(), getWidth(), getHeight(), isMouseOver(mx, my) ? 1 : 0, isFocused(),
                        active, 1, YzuiTheme.ButtonStyle.TEXT);
                var connection = Minecraft.getInstance().getConnection();
                @SuppressWarnings("null")
                var info = connection == null ? null : connection.getPlayerInfo(id);
                int x = getX() + 6, cy = getY() + 5;
                RoundedRect.fill(g, x, cy, 18, 18, 4, YzuiTheme.secondaryContainer());
                if (info != null) {
                    var texture = info.getSkin().body().texturePath();
                    g.blit(RenderPipelines.GUI_TEXTURED, texture, x + 1, cy + 1, 8, 8, 16, 16, 8, 8, 64, 64);
                    g.blit(RenderPipelines.GUI_TEXTURED, texture, x + 1, cy + 1, 40, 8, 16, 16, 8, 8, 64, 64);
                } else
                    MdiIcon.ACCOUNT.renderCentered(g, x, cy, 18, 18, YzuiTheme.textMuted());
                String statusKey = info == null ? "players_offline" : "players_online";
                @SuppressWarnings("null")
                int statusWidth = Math.min(54, font.width(MapTexts.text(statusKey)) + 8);
                YzuiTheme.label(g, font, getMessage(), x + 26, cy + 4, getWidth() - 44 - statusWidth, YzuiTheme.text(),
                        false);
                YzuiTheme.label(g, font, MapTexts.text(statusKey), getX() + getWidth() - statusWidth - 5, cy + 4,
                        statusWidth, info == null ? YzuiTheme.textMuted() : YzuiTheme.success(), true);
                if (isFocused())
                    g.outline(getX(), getY(), getWidth(), getHeight(), YzuiTheme.primary());
            }
        };
        @SuppressWarnings("null")
        Component detail = Component.literal(name(id)).append("\n" + id);
        if (target != null)
            detail = detail.copy().append("\n").append(locationText(target));
        player.setTooltip(Tooltip.create(detail));
        addRowWidget(id + "/name", player);
        int actions = picker != null ? 1 : tab == Tab.VISIBLE || tab == Tab.INCOMING ? 3 : tab == Tab.ALLOWED ? 2 : 1;
        int w = (panelWidth - 40 - (actions - 1) * 4) / actions, x = panelX + 20, ay = y + rowHeight - 26;
        if (picker != null) {
            action(id, x, ay, w,
                    picker == MapSocialPayload.Action.ALLOW ? "share_add"
                            : picker == MapSocialPayload.Action.REQUEST ? "share_request" : "share_block",
                    picker, true);
            mutations.add(player);
        } else
            switch (tab) {
                case VISIBLE -> {
                    rowButton(id + "/locate", x, ay, w, "locate", () -> locate(id, false));
                    rowButton(id + "/track", x + w + 4, ay, w, "players_track", () -> locate(id, true));
                    action(id, x + (w + 4) * 2, ay, w, "share_block", MapSocialPayload.Action.BLOCK, false);
                }
                case ALLOWED -> {
                    action(id, x, ay, w, "players_remove", MapSocialPayload.Action.REMOVE, false);
                    action(id, x + w + 4, ay, w, "share_block", MapSocialPayload.Action.BLOCK, false);
                }
                case INCOMING -> {
                    action(id, x, ay, w, "share_accept", MapSocialPayload.Action.ACCEPT, true);
                    action(id, x + w + 4, ay, w, "share_reject", MapSocialPayload.Action.REJECT, false);
                    action(id, x + (w + 4) * 2, ay, w, "share_block", MapSocialPayload.Action.BLOCK, false);
                }
                case BLOCKED -> action(id, x, ay, w, "players_unblock", MapSocialPayload.Action.UNBLOCK, false);
            }
    }

    private void addRowWidget(String key, TransparentButton widget) {
        rowWidgets.put(key, addRenderableWidget(widget));
    }

    @SuppressWarnings("null")
    private TransparentButton rowButton(String key, int x, int y, int width, String label, Runnable run) {
        var button = new TransparentButton(x, y, width, 20, MapTexts.text(label), run);
        button.setTextInsets(3, 3);
        button.setTooltip(Tooltip.create(MapTexts.text(label)));
        addRowWidget(key, button);
        return button;
    }

    @SuppressWarnings("null")
    private void action(UUID id, int x, int y, int width, String key, MapSocialPayload.Action action, boolean primary) {
        var control = rowButton(id + "/" + action, x, y, width, key, () -> submit(action, id, false));
        control.setStyle(primary ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TEXT);
        if (action == MapSocialPayload.Action.BLOCK || action == MapSocialPayload.Action.REMOVE)
            control.setTextColor(YzuiTheme::error);
        if (action == MapSocialPayload.Action.BLOCK)
            control.setTooltip(Tooltip.create(MapTexts.text("players_blocked_hint")));
        mutations.add(control);
    }

    private Component locationText(MapClient.Radar target) {
        return MapTexts.dimension(target.dimension()).copy().append(" · " + (int) Math.floor(target.x()) + ", "
                + (int) Math.floor(target.y()) + ", " + (int) Math.floor(target.z()));
    }

    private void locate(UUID id, boolean track) {
        var target = MapClient.visiblePlayers().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
        if (target == null) {
            showNotice("no_visible_players", true);
            return;
        }
        owner.locateRadar(target, track);
    }

    private void submit(MapSocialPayload.Action action, UUID id, boolean blacklist) {
        if (!editable())
            return;
        sharing.pending = new Pending(action, System.currentTimeMillis());
        MapClient.social(action, id, blacklist);
        sharing.lastSendTick = sharing.ticks;
        showNotice("players_pending", false);
        refreshEnabled();
        DebugLogger.CLIENT.debug("MapPlayers", "提交位置共享操作：{} / {}", action, id);
    }

    @SuppressWarnings("null")
    private void refreshEnabled() {
        mutations.forEach(control -> control.active = editable());
        if (choosingMode && sharing.state != null && mutations.size() == 2)
            for (int i = 0; i < 2; i++)
                mutations.get(i).setStyle(
                        sharing.state.blacklist() == (i == 1) ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL);
        if (scope != null)
            scope.active = editable();
        if (sharingSwitch != null) {
            sharingSwitch.active = editable() && ClientPlayNetworking.canSend(MapActionPayload.ID);
            sharingSwitch.setMessage(sharingLabel());
            sharingSwitch.setChecked(sharing.state != null && sharing.state.positionShared());
        }
        var add = rowWidgets.get("add");
        if (add != null)
            add.active = editable() && add.visible;
    }

    private void showNotice(String key, boolean failure) {
        sharing.notice = MapTexts.text(key);
        sharing.noticeFailure = failure;
        sharing.noticeUntil = System.currentTimeMillis() + 6000;
        dirty = true;
    }

    @Override
    public void tick() {
        sharing.ticks++;
        var latest = MapClient.social();
        if (latest != sharing.state) {
            sharing.state = latest;
            if (sharing.pending != null && sharing.state != null
                    && List.of("saved", "request_sent", "denied", "limit").contains(sharing.state.result())) {
                var action = sharing.pending.action();
                boolean success = sharing.state.result().equals("saved") || sharing.state.result().equals("request_sent");
                sharing.pending = null;
                showNotice(
                        success ? action == MapSocialPayload.Action.REQUEST ? "players_request_sent" : "players_saved"
                                : sharing.state.result().equals("limit") ? "players_limit" : "players_denied",
                        !success);
                if (success && hasParent()) { goBack(); return; }
            } else
                refreshRows();
        }
        if (sharing.pending != null) {
            if (System.currentTimeMillis() - sharing.pending.started() > 8000 || !available()) {
                sharing.pending = null;
                sharing.refreshRequested = true;
                showNotice("players_timeout", true);
            }
        } else if (!sharing.sharingPending && (sharing.state == null || sharing.refreshRequested) && sharing.ticks - sharing.lastSendTick >= 40) {
            // 规则修改和收到申请均由服务端主动推送；只在初次加载或超时后补取，避免轮询占用操作限流。
            fetch();
        }
        if (sharing.pending == null && !sharing.notice.getString().isEmpty() && System.currentTimeMillis() >= sharing.noticeUntil) {
            sharing.notice = Component.empty();
            dirty = true;
        }
        if (dirty || sharing.ticks % 20 == 0)
            refreshRows();
        if (focusSearch && search != null) {
            setFocused(search);
            focusSearch = false;
        }
        refreshEnabled();
    }

    @Override
    protected void content(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (choosingMode) {
            label(g, MapTexts.text("players_scope"), panelX + 12, panelY + 39, panelWidth - 24);
            int y = panelY + 91;
            for (String key : List.of("players_scope_list_hint", "players_scope_all_hint")) {
                YzuiTheme.wrapped(g, font, MapTexts.text(key), panelX + 20, y, panelWidth - 40, 2,
                        YzuiTheme.textMuted());
                y += compact ? 66 : 82;
            }
        } else {
            if (!compact)
                label(g, MapTexts.text(picker == null ? "players_subtitle"
                        : picker == MapSocialPayload.Action.ALLOW ? "share_add"
                                : picker == MapSocialPayload.Action.REQUEST ? "share_request" : "share_block"),
                        panelX + 12, panelY + 33, panelWidth - 24);
            if (picker != null && compact)
                label(g, MapTexts.text(picker == MapSocialPayload.Action.ALLOW ? "share_add"
                        : picker == MapSocialPayload.Action.REQUEST ? "share_request" : "share_block"), panelX + 12,
                        panelY + 42, panelWidth - 24);
            if (!compact)
                label(g, sectionHint(), panelX + 12, searchY + 28, panelWidth - 24);
            for (var row : rows) {
                RoundedRect.fill(g, panelX + 12, row.y(), panelWidth - 24, rowHeight - 4, 6, YzuiTheme.surfaceHigh());
                if (!compact && row.location() != null)
                    YzuiTheme.label(g, font, locationText(row.location()), panelX + 20, row.y() + 27, panelWidth - 40,
                            YzuiTheme.textMuted(), false);
            }
            if (count == 0 || !available()) {
                String key = !available() ? "players_unavailable"
                        : sharing.state == null ? "players_loading"
                                : !query.isBlank() || picker != null
                                        ? "players_no_match"
                                        : "players_empty_" + tab.name().toLowerCase(Locale.ROOT);
                YzuiTheme.wrapped(g, font, MapTexts.text(key), panelX + 20, listTop + 10, panelWidth - 40, 3,
                        YzuiTheme.textMuted());
            }
            var status = sharing.notice.getString().isEmpty() ? MapTexts.text("page", page + 1, pages) : sharing.notice;
            int color = sharing.notice.getString().isEmpty() ? YzuiTheme.textMuted()
                    : sharing.noticeFailure ? YzuiTheme.error() : YzuiTheme.primary();
            YzuiTheme.label(g, font, status, panelX + 42, footer + 7, panelWidth - 84, color, true);
        }
        if (choosingMode && !sharing.notice.getString().isEmpty())
            YzuiTheme.label(g, font, sharing.notice, panelX + 12, footer - 12, panelWidth - 24,
                    sharing.noticeFailure ? YzuiTheme.error() : YzuiTheme.primary(), false);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isMouseOver(x, y))
            return false;
        if (!choosingMode && vertical != 0 && capacity > 0) {
            page += vertical > 0 ? -1 : 1;
            refreshRows();
        }
        return true;
    }
}
