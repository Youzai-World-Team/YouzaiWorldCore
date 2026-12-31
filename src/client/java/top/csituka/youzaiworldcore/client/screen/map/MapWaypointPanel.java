package top.csituka.youzaiworldcore.client.screen.map;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.map.MapClient;
import top.csituka.youzaiworldcore.client.map.MapCoordinates;
import top.csituka.youzaiworldcore.client.map.MapGroupIcons;
import top.csituka.youzaiworldcore.client.map.MapPersonalData;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiContextMenu;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiScrollButton;
import top.csituka.youzaiworldcore.map.MapWaypoint;
import top.csituka.youzaiworldcore.map.MapWaypointGroup;
import top.csituka.youzaiworldcore.network.MapActionPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 路径点管理：同页维度树、自建分组与卡片列表，名称、图标及归属存入客户端地图 SQLite。 */
@SuppressWarnings("null")
final class MapWaypointPanel extends MapOverlayPanel {
    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private enum Filter { ALL, ANCHORS, GROUP }
    private enum View { LIST, ACTIONS, CATEGORY }
    private record Branch(String dimension, Filter filter, MapWaypointGroup group, Component label, boolean root, boolean last) { }
    private record Entry(String key, MdiIcon icon, Runnable action, boolean enabled, YzuiTheme.ButtonStyle style) { }
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final Set<String> expanded = new HashSet<>();
    private final YzuiScroll treeScroll = new YzuiScroll();
    private final List<TransparentButton> rows = new ArrayList<>(), actions = new ArrayList<>();
    private final List<BranchRow> branches = new ArrayList<>();
    private List<MapWaypointGroup> groupSnapshot = List.of();
    private List<MapWaypoint> snapshot = List.of(), matches = List.of(), visiblePoints = List.of();
    private String query = "", dimension;
    private MapWaypointGroup group = MapWaypointGroup.UNGROUPED, categoryValue = MapWaypointGroup.UNGROUPED;
    private Filter filter = Filter.ALL;
    private final View view;
    private final MapWaypointPanel manager;
    private int page, capacity, treeOffset, treeCapacity, treeCount, sidebar, treeX, treeTop, treeBottom,
            listX, listWidth, listTop, listBottom, rowHeight, footer, actionTop;
    private UUID selected, navigationSnapshot;
    private boolean compact, narrow, dirty, pending, deleteArmed;
    private EditBox searchBox;
    private TransparentButton previous, next, editGroupButton, moveGroupButton;

    public MapWaypointPanel(YzWorldMapScreen owner) {
        super(owner, "waypoints", MdiIcon.PIN, TWO_COLUMNS);
        manager = this;
        view = View.LIST;
        dimension = owner.mapDimension();
        expanded.add(dimension);
        DebugLogger.CLIENT.debug("MapWaypoints", "打开路径点分组树管理器：{}", dimension);
    }

    /** 操作页保留进入时的筛选范围，列表本身仍持有分组树、搜索框和页码。 */
    private MapWaypointPanel(MapWaypointPanel manager, View view, boolean deleting) {
        super(manager.owner, view == View.CATEGORY ? "rename_group" : "manager_more", MdiIcon.PIN,
                view == View.CATEGORY ? WIDE : 360);
        this.manager = manager;
        this.view = view;
        dimension = manager.dimension;
        filter = manager.filter;
        query = manager.query;
        group = manager.group;
        selected = manager.selected;
        categoryValue = filter == Filter.GROUP && group.editable() ? group : MapWaypointGroup.UNGROUPED;
        deleteArmed = deleting;
    }

    @Override protected void init() {
        boolean searchFocused = searchBox != null && getFocused() == searchBox;
        super.init(); rows.clear(); branches.clear(); actions.clear(); searchBox = null;
        compact = panelHeight < 340; narrow = panelWidth < TWO_COLUMNS;
        footer = panelY + panelHeight - 32; snapshot = MapClient.waypoints();
        navigationSnapshot = MapClient.navigation();
        groupSnapshot = MapPersonalData.groups(); group = MapPersonalData.resolveGroup(group.id());
        if (view == View.CATEGORY) { buildCategory(); return; }
        if (view == View.ACTIONS) { buildActions(); return; }
        sidebar = Math.clamp((panelWidth - 24) / 3, 116, 260);
        treeX = panelX + 12;
        listX = treeX + sidebar + 14; listWidth = panelWidth - 24 - sidebar - 14;
        int searchY = panelY + (compact ? 36 : 48);
        int newWidth = narrow ? 24 : 76;
        control(treeX + sidebar - 52, searchY - 1, 24, MapTexts.text("new_group"), "new_group", () -> editGroup(true))
                .setIcon(MdiIcon.PLUS);
        editGroupButton = control(treeX + sidebar - 24, searchY - 1, 24, MapTexts.text("edit_group"),
                "edit_group", () -> editGroup(false)).setIcon(MdiIcon.EDIT);
        searchBox = field(listX, searchY, listWidth - newWidth - 6, "search", query, 128, value -> { query = value; page = 0; dirty = true; });
        searchBox.setHint(MapTexts.text("search"));
        var create = control(listX + listWidth - newWidth, searchY - 1, newWidth, MapTexts.text("new_point"), "new_point", this::newPoint);
        if (narrow) create.setIcon(MdiIcon.PLUS);
        listTop = searchY + 30; actionTop = footer - 50; listBottom = actionTop - 6;
        treeTop = listTop; treeBottom = footer - 38;
        rowHeight = compact ? 34 : 58; capacity = Math.max(1, (listBottom - listTop) / rowHeight);
        previous = control(listX, footer, 24, MapTexts.text("previous"), "previous", () -> { page--; refresh(); })
            .setIcon(MdiIcon.CHEVRON_LEFT);
        next = control(listX + listWidth - 24, footer, 24, MapTexts.text("next"), "next", () -> { page++; refresh(); })
            .setIcon(MdiIcon.CHEVRON_RIGHT);
        categoryButtons(treeX, footer - 28, sidebar);
        refresh(); if (searchFocused) setFocused(searchBox);
    }

    private TransparentButton control(int x, int y, int width, Component label, String key, Runnable action) {
        var button = button(x, y, width, label, action); button.setTooltip(Tooltip.create(MapTexts.text(key))); return button;
    }
    @Override protected void renderError(GuiGraphicsExtractor g) {
        if (view == View.LIST) label(g, error, listX, footer - 12, listWidth);
        else super.renderError(g);
    }
    private boolean matches(MapWaypoint point, String dim, Filter kind, MapWaypointGroup category) {
        if (!point.dimension().equals(dim)) return false;
        return switch (kind) {
            case ALL -> true;
            case ANCHORS -> MapClient.isAnchor(point);
            case GROUP -> MapPersonalData.groupOf(point).id().equals(category.id()) && !MapClient.isAnchor(point);
        };
    }
    private List<MapWaypoint> filtered() {
        String search = query.strip().toLowerCase(Locale.ROOT);
        return snapshot.stream().filter(point -> matches(point, dimension, filter, group))
                .filter(point -> (MapTexts.waypoint(point).getString() + " " + MapGroupIcons.label(MapPersonalData.groupOf(point)).getString() + " "
                        + point.dimension() + " " + point.x() + " " + point.y() + " " + point.z()).toLowerCase(Locale.ROOT).contains(search)).toList();
    }
    private List<MapWaypoint> privateMatches() { return filtered().stream().filter(p -> !MapClient.isAnchor(p)).toList(); }
    private MapWaypoint selectedPoint() { return snapshot.stream().filter(point -> point.id().equals(selected)).findFirst().orElse(null); }
    private int maxPage() { return Math.max(0, (matches.size() - 1) / capacity); }

    private void refresh() {
        owner.dismissRowMenu(this);
        snapshot = MapClient.waypoints(); dirty = false; matches = filtered(); page = Math.clamp(page, 0, maxPage());
        if (selected != null && matches.stream().noneMatch(point -> point.id().equals(selected))) selected = null;
        for (var row : rows) removeWidget(row); rows.clear();
        visiblePoints = matches.subList(Math.min(page * capacity, matches.size()), Math.min((page + 1) * capacity, matches.size()));
        for (int i = 0; i < visiblePoints.size(); i++) rows.add(addRenderableWidget(new PointRow(visiblePoints.get(i), listTop + i * rowHeight)));
        previous.active = page > 0; next.active = page < maxPage();
        editGroupButton.active = filter == Filter.GROUP && group.editable();
        moveGroupButton.active = !groupableMatches().isEmpty();
        buildTree();
        refreshSelection();
    }
    private void refreshSelection() {
        for (var action : actions) removeWidget(action); actions.clear();
        var point = selectedPoint(); if (point == null) return;
        int cell = (listWidth - 12) / 4;
        String[] keys = {"locate", point.id().equals(MapClient.navigation()) ? "stop_navigation" : "navigate", "point_actions", "manager_more"};
        Runnable[] runs = {() -> owner.locatePoint(point), () -> { MapClient.navigate(point.id().equals(MapClient.navigation()) ? null : point.id()); refreshSelection(); },
                () -> owner.openPoint(point, false), () -> openChild(new MapWaypointPanel(this, View.ACTIONS, false))};
        MdiIcon[] icons = {MdiIcon.TARGET, point.id().equals(MapClient.navigation()) ? MdiIcon.STOP : MdiIcon.NAVIGATE,
                MdiIcon.LIST, MdiIcon.MORE};
        for (int i = 0; i < keys.length; i++) {
            var action = control(listX + i * (cell + 4), actionTop + 14, cell, MapTexts.text(keys[i]), keys[i], runs[i]);
            if (narrow) action.setIcon(icons[i]);
            actions.add(action);
        }
    }
    private void buildTree() {
        var ripples = new YzuiRipple.Rebuild();
        ripples.capture(branches);
        for (var button : branches) removeWidget(button); branches.clear();
        var entries = new ArrayList<Branch>();
        var dimensions = new LinkedHashSet<>(MapClient.dimensions()); dimensions.add(dimension); snapshot.forEach(point -> dimensions.add(point.dimension()));
        for (String dim : dimensions) {
            entries.add(new Branch(dim, Filter.ALL, MapWaypointGroup.UNGROUPED, MapTexts.dimension(dim), true, false));
            if (!expanded.contains(dim)) continue;
            entries.add(new Branch(dim, Filter.ANCHORS, MapWaypointGroup.UNGROUPED, MapTexts.text("activated_anchors"), false, false));
            for (var value : MapPersonalData.groups()) entries.add(new Branch(dim, Filter.GROUP, value,
                    MapGroupIcons.label(value), false, value.equals(MapPersonalData.groups().getLast())));
        }
        treeCount = entries.size(); treeCapacity = Math.max(1, (treeBottom - treeTop) / 24);
        treeScroll.sample(treeCount - treeCapacity);
        treeOffset = treeScroll.rowAt(0, 24);
        for (int i = 0; i <= treeCapacity && treeOffset + i < entries.size(); i++) {
            var branch = entries.get(treeOffset + i);
            long count = snapshot.stream().filter(p -> matches(p, branch.dimension(), branch.filter(), branch.group())).count();
            var row = new BranchRow(branch, count, treeTop + (treeOffset + i) * 24 - treeScroll.pixels(24));
            ripples.restore(row);
            branches.add(addRenderableWidget(row));
        }
    }
    private void selectBranch(Branch branch) {
        dimension = branch.dimension(); filter = branch.filter(); group = branch.group(); selected = null; page = 0;
        DebugLogger.CLIENT.debug("MapWaypoints", "选择分组：{} / {} / {}", dimension, filter, group);
        refresh();
    }
    private void toggleBranch(Branch branch) {
        if (!expanded.add(branch.dimension())) expanded.remove(branch.dimension());
        DebugLogger.CLIENT.debug("MapWaypoints", "分组展开：{} = {}", branch.dimension(), expanded.contains(branch.dimension()));
        buildTree();
        for (var row : branches) if (row.branch.equals(branch)) { setFocused(row); break; }
    }
    private void categoryButtons(int x, int y, int width) {
        moveGroupButton = control(x, y, width, MapTexts.text("rename_group"), "rename_group", this::editCategory);
        control(x, y + 28, width, MapTexts.text("toggle_group"), "toggle_group", () -> {
            var points = privateMatches();
            MapPersonalData.setEnabled(points.stream().map(MapWaypoint::id).collect(Collectors.toSet()), points.stream().anyMatch(p -> !p.enabled())); dirty = true;
        });
    }
    private List<MapWaypoint> groupableMatches() { return filtered().stream().filter(point -> point.kind() != MapWaypoint.Kind.DEATH && !MapClient.isAnchor(point)).toList(); }
    private void editCategory() { openChild(new MapWaypointPanel(this, View.CATEGORY, false)); }
    private void buildCategory() {
        MapGroupButton.selector(this, panelX + 12, panelY + 82, panelWidth - 24, () -> categoryValue,
                value -> { categoryValue = value; init(); }, this::addRenderableWidget, !manager.pending);
        int half = (panelWidth - 30) / 2;
        button(panelX + 12, footer, half, MapTexts.text("save"), () -> {
            if (!MapPersonalData.group(groupableMatches(), categoryValue)) { error = MapTexts.text("invalid_group"); return; }
            manager.groupChanged(categoryValue);
            goBack();
        }).setStyle(YzuiTheme.ButtonStyle.FILLED);
        button(panelX + 18 + half, footer, half, MapTexts.text("cancel"), this::goBack);
    }
    private void editGroup(boolean creating) {
        if (!creating && (filter != Filter.GROUP || !group.editable())) return;
        new MapGroupEditScreen(owner, creating ? null : group, this::groupChanged)
                .openFrom(this, creating ? MdiIcon.PLUS : MdiIcon.EDIT, 320);
    }
    private void groupChanged(MapWaypointGroup value) {
        group = value; filter = Filter.GROUP; selected = null; page = 0;
        expanded.add(dimension); dirty = true;
    }
    private void newPoint() {
        var player = Minecraft.getInstance().player; if (player == null) return;
        var point = MapClient.newPoint(MapClient.dimension(), player.getBlockX(), player.getBlockY(), player.getBlockZ());
        if (dimension.equals(MapClient.dimension()) && filter == Filter.GROUP && !group.equals(MapWaypointGroup.DEATH)) point = point.withGroup(group);
        owner.openPoint(point, true);
    }
    /** 右键菜单和“更多操作”共用同一组命令、权限检查和删除确认。 */
    private List<Entry> pointActions(MapWaypoint point) {
        var privatePoints = privateMatches();
        int index = privatePoints.indexOf(point);
        var entries = new ArrayList<Entry>();
        entries.add(new Entry("locate", MdiIcon.TARGET, () -> owner.locatePoint(point), true, YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry(point.id().equals(MapClient.navigation()) ? "stop_navigation" : "navigate",
                point.id().equals(MapClient.navigation()) ? MdiIcon.STOP : MdiIcon.NAVIGATE,
                () -> { MapClient.navigate(point.id().equals(MapClient.navigation()) ? null : point.id()); init(); },
                true, YzuiTheme.ButtonStyle.FILLED));
        // 无传送权限时直接不生成按钮，避免留下永远禁用的入口。
        if (MapClient.canTeleport())
            entries.add(new Entry("teleport", MdiIcon.PORTAL, () -> request(MapActionPayload.Action.TELEPORT, point),
                    true, YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry("copy", MdiIcon.COPY, () -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(MapCoordinates.coordinate(point));
            error = MapTexts.text("copied");
        }, true, YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry("share_chat", MdiIcon.SHARE, () -> MapCoordinates.share(point), true, YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry(point.enabled() ? "hide_point" : "show_point",
                point.enabled() ? MdiIcon.EYE_OFF : MdiIcon.EYE, () -> {
            MapPersonalData.put(point.withEnabled(!point.enabled())); init();
        }, !MapClient.isAnchor(point), YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry("move_up", MdiIcon.ARROW_UP, () -> {
            MapPersonalData.swap(point.id(), privatePoints.get(index - 1).id()); init();
        }, index > 0, YzuiTheme.ButtonStyle.TEXT));
        entries.add(new Entry("move_down", MdiIcon.ARROW_DOWN, () -> {
            MapPersonalData.swap(point.id(), privatePoints.get(index + 1).id()); init();
        }, index >= 0 && index + 1 < privatePoints.size(), YzuiTheme.ButtonStyle.TEXT));
        entries.add(new Entry("edit_point", MdiIcon.EDIT, () -> owner.openPoint(point, false), editable(point),
                YzuiTheme.ButtonStyle.TONAL));
        entries.add(new Entry(deleteArmed ? "confirm_delete" : "delete", MdiIcon.TRASH, () -> {
            if (view == View.LIST) { openChild(new MapWaypointPanel(this, View.ACTIONS, true)); return; }
            if (!deleteArmed) { deleteArmed = true; init(); return; }
            MapPersonalData.remove(point.id());
            manager.selected = null;
            goBack();
        }, editable(point), YzuiTheme.ButtonStyle.DANGER));
        return entries;
    }

    private void buildActions() {
        var point = selectedPoint();
        if (point == null) return;
        var entries = pointActions(point);

        int columns = compact ? 3 : 2, gap = 6, rowHeight = compact ? 22 : 24, rowGap = compact ? 4 : 6;
        int cell = Math.max(40, (panelWidth - 30 - gap * (columns - 1)) / columns);
        int top = panelY + (compact ? 76 : 92);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            var button = control(panelX + 12 + i % columns * (cell + gap),
                    top + i / columns * (rowHeight + rowGap), cell, MapTexts.text(entry.key()),
                    entry.key(), entry.action());
            button.setHeight(rowHeight);
            button.setStyle(entry.style());
            button.setLeadingIcon(entry.icon());
            button.active = entry.enabled() && !manager.pending;
        }
        button(panelX + 12, footer, panelWidth - 24, MapTexts.text("manager_back"), this::goBack)
                .setLeadingIcon(MdiIcon.BACK);
    }
    private boolean editable(MapWaypoint point) {
        return !MapClient.isAnchor(point);
    }
    private void request(MapActionPayload.Action action, MapWaypoint point) {
        if (manager.pending) return;
        manager.pending = MapClient.send(action, point, (success, key) -> {
            manager.pending = false;
            manager.error = error = MapTexts.text(key);
            manager.dirty = dirty = true;
        });
        if (manager.pending) error = MapTexts.text("request_sent");
        init();
    }
    @Override void onReturned() {
        if (view == View.LIST) refresh();
        else if (view == View.ACTIONS) init();
    }
    @Override boolean canResume() {
        return view != View.ACTIONS || MapClient.waypoints().stream().anyMatch(point -> point.id().equals(selected));
    }
    @Override public void tick() {
        if (!canResume()) {
            goBack();
            return;
        }
        boolean navigationChanged = !Objects.equals(navigationSnapshot, MapClient.navigation());
        navigationSnapshot = MapClient.navigation();
        if (view != View.CATEGORY && (dirty || navigationChanged || !snapshot.equals(MapClient.waypoints()) || !groupSnapshot.equals(MapPersonalData.groups()))) {
            if (!groupSnapshot.equals(MapPersonalData.groups())) { init(); return; }
            if (view == View.LIST) refresh(); else { dirty = false; init(); }
        }
    }
    private void renderActionHeader(GuiGraphicsExtractor g, MapWaypoint point) {
        int left = panelX + 12, w = panelWidth - 24, top = panelY + (compact ? 32 : 34), h = compact ? 38 : 52;
        RoundedRect.fill(g, left, top, w, h, 10, YzuiTheme.surfaceHigh());
        g.fill(left + 8, top + 9, left + 11, top + h - 9, point.color());
        YzuiTheme.label(g, font, MapTexts.waypoint(point), left + 20, top + (compact ? 6 : 7), w - 32,
                YzuiTheme.text(), false);
        YzuiTheme.label(g, font, Component.literal("X " + point.x() + "  Y " + point.y() + "  Z " + point.z()),
                left + 20, top + (compact ? 21 : 22), w - 32, YzuiTheme.textMuted(), false);
        if (!compact) {
            var group = MapPersonalData.groupOf(point);
            MapGroupIcons.render(g, group, left + 20, top + 36, 10, YzuiTheme.textMuted());
            YzuiTheme.label(g, font, MapGroupIcons.label(group), left + 33, top + 37, w - 45,
                    YzuiTheme.textMuted(), false);
        }
    }
    @Override protected void content(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (view == View.CATEGORY) {
            label(g, MapTexts.text("waypoints_group_scope", groupableMatches().size()), panelX + 12, panelY + 58, panelWidth - 24); return;
        }
        if (view == View.ACTIONS) {
            var point = selectedPoint();
            if (point != null) renderActionHeader(g, point);
            return;
        }
        label(g, MapTexts.text("group"), treeX + 4, listTop - 24, sidebar - 60);
        g.fill(listX - 8, panelY + 36, listX - 7, footer + 22, YzuiTheme.outlineVariant());
        treeScroll.sample(treeCount - treeCapacity);
        if (treeScroll.rowAt(0, 24) != treeOffset) buildTree();
        int y = treeTop - treeScroll.pixels(24) % 24;
        for (var branch : branches) {
            branch.positionRow(y);
            y += 24;
        }
        if (treeCount > treeCapacity) {
            scrollbar.draw(g, treeX, treeX + sidebar - 2, treeTop, treeCapacity * 24,
                    treeCapacity, treeCount, treeScroll.position(), mx, my, 1f);
        }
        if (visiblePoints.isEmpty()) label(g, MapTexts.text("no_points"), listX + 6, listTop + 12, listWidth - 12);
        var point = selectedPoint(); label(g, point == null ? MapTexts.text("manager_select") : MapTexts.waypoint(point), listX, actionTop, listWidth);
        var pageLabel = narrow ? Component.literal((page + 1) + " / " + (maxPage() + 1)) : MapTexts.text("page", page + 1, maxPage() + 1).copy().append(" · " + matches.size());
        YzuiTheme.label(g, font, pageLabel, listX + 28, footer + 7, listWidth - 56, YzuiTheme.textMuted(), true);
    }
    /** 连接线用几何绘制，不依赖字体的树形字符；滚动截断后仍保留连续的父级竖线。 */
    private final class BranchRow extends YzuiScrollButton {
        private final Branch branch;
        private final String count;
        private String dimensionName;
        BranchRow(Branch branch, long count, int y) {
            super(treeX, y, sidebar - (treeCount > treeCapacity ? 6 : 0), 24, branch.label(), () -> selectBranch(branch),
                    treeTop, treeTop + treeCapacity * 24);
            this.branch = branch; this.count = Long.toString(count);
            dimensionName = MapTexts.dimension(branch.dimension()).getString();
            setTooltip(Tooltip.create(MapTexts.dimension(branch.dimension()).copy().append(" / ").append(branch.label()).append(" · " + count)));
        }
        @Override public void onClick(MouseButtonEvent event, boolean actual) {
            if (branch.root() && event.x() < getX() + 18) {
                YzuiRipple.press(this, event);
                toggleBranch(branch);
            } else super.onClick(event, actual);
        }
        @Override public boolean keyPressed(KeyEvent event) {
            if (isFocused() && branch.root() && (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT)) {
                if (expanded.contains(branch.dimension()) != (event.key() == InputConstants.KEY_RIGHT)) {
                    YzuiRipple.center(this);
                    toggleBranch(branch);
                }
                return true;
            }
            return super.keyPressed(event);
        }
        @Override protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
            var dimensionLabel = MapTexts.dimension(branch.dimension());
            if (!dimensionName.equals(dimensionLabel.getString())) {
                dimensionName = dimensionLabel.getString();
                if (branch.root()) setMessage(dimensionLabel);
                setTooltip(Tooltip.create(dimensionLabel.copy().append(" / ")
                        .append(branch.root() ? dimensionLabel : branch.label()).append(" · " + count)));
            }
            boolean chosen = dimension.equals(branch.dimension()) && filter == branch.filter() && group.equals(branch.group());
            var style = chosen ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TEXT;
            int x = getX(), y = getY(), indent = branch.root() ? 0 : 20;
            YzuiRipple.button(g, this, x + indent, y, getWidth() - indent, getHeight(), isMouseOver(mx, my) ? 1 : 0, isFocused(), true, 1, style);
            int lineColor = YzuiTheme.textMuted(), textColor = chosen ? YzuiTheme.onPrimary() : YzuiTheme.text();
            if (branch.root()) {
                boolean open = expanded.contains(branch.dimension());
                int arrowColor = chosen ? YzuiTheme.onPrimary() : YzuiTheme.text();
                (open ? MdiIcon.CHEVRON_DOWN : MdiIcon.CHEVRON_RIGHT).renderCentered(g, x, y, 16, getHeight(), arrowColor);
                if (open) g.fill(x + 8, y + 17, x + 10, y + 24, lineColor);
            } else {
                // 中间节点为 ├，最后一个子节点为 └；竖线与相邻行无缝连接。
                g.fill(x + 8, y, x + 10, y + (branch.last() ? 13 : 24), lineColor);
                g.fill(x + 8, y + 11, x + 20, y + 13, lineColor);
            }
            int textX = x + (branch.root() ? 19 : 24), countWidth = font.width(count);
            var name = branch.root() ? dimensionLabel : branch.label();
            if (branch.root() && branch.dimension().equals(MapClient.dimension()) && !narrow) {
                MdiIcon.TARGET.renderCentered(g, textX, y, 16, getHeight(), textColor);
                textX += 16;
            }
            if (branch.filter() == Filter.GROUP) {
                MapGroupIcons.render(g, branch.group(), textX + 2, y + 4, 16, textColor);
                textX += 22;
            }
            YzuiTheme.label(g, font, name, textX, y + 8, getWidth() - (textX - x) - countWidth - 10, textColor, false);
            YzuiTheme.label(g, font, Component.literal(count), x + getWidth() - countWidth - 4, y + 8, countWidth, textColor, false);
        }
    }
    private final class PointRow extends TransparentButton {
        private final MapWaypoint point;
        PointRow(MapWaypoint point, int y) {
            super(listX, y, listWidth, rowHeight - 4, MapTexts.waypoint(point), () -> { selected = point.id(); refreshSelection(); }); this.point = point;
            setTooltip(Tooltip.create(MapTexts.waypoint(point).copy().append("\n").append(MapGroupIcons.label(MapPersonalData.groupOf(point)))
                    .append("\n" + point.x() + " / " + point.y() + " / " + point.z() + "\n" + date(point))));
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
            boolean chosen = point.id().equals(selected); var style = chosen ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL;
            YzuiRipple.button(g, this, getX(), getY(), getWidth(), getHeight(), isMouseOver(mx, my) ? 1 : 0, isFocused(), true, 1, style);
            int color = chosen ? YzuiTheme.onPrimary() : point.enabled() ? YzuiTheme.text() : YzuiTheme.textMuted();
            g.fill(getX() + 6, getY() + 7, getX() + 9, getY() + getHeight() - 7, point.color());
            YzuiTheme.label(g, font, MapTexts.waypoint(point), getX() + 16, getY() + (compact ? 4 : 7), getWidth() - (compact ? 44 : 24), color, false);
            YzuiTheme.label(g, font, Component.literal("X " + point.x() + " · Y " + point.y() + " · Z " + point.z()), getX() + 16, getY() + (compact ? 17 : 23), getWidth() - 24, color, false);
            if (compact) MapGroupIcons.render(g, MapPersonalData.groupOf(point), getX() + getWidth() - 21, getY() + 2, 14, color);
            else {
                MapGroupIcons.render(g, MapPersonalData.groupOf(point), getX() + 16, getY() + 35, 16, color);
                YzuiTheme.label(g, font, MapGroupIcons.label(MapPersonalData.groupOf(point)).copy().append(" · " + date(point)),
                        getX() + 38, getY() + 39, getWidth() - 46, color, false);
            }
        }
    }
    private static String date(MapWaypoint point) { return point.createdAt() <= 0 ? "—" : DATE.format(Instant.ofEpochMilli(point.createdAt()).atZone(ZoneId.systemDefault())); }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean actual) {
        if (view == View.LIST && event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                if (!row.isMouseOver(event.x(), event.y())) continue;
                var point = visiblePoints.get(i);
                selected = point.id();
                deleteArmed = false;
                refreshSelection();
                var commands = pointActions(point).stream().map(entry -> new YzuiContextMenu.Item(
                        MapTexts.text(entry.key()), entry.icon(), entry.action(), entry.enabled() && !manager.pending,
                        entry.style() == YzuiTheme.ButtonStyle.DANGER)).toList();
                owner.showContextMenu(event.x(), event.y(), row, commands);
                return true;
            }
        }
        return super.mouseClicked(event, actual);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isMouseOver(x, y) || vertical == 0) return false;
        if (view == View.LIST && x >= treeX && x < treeX + sidebar && y >= treeTop && y < treeBottom) {
            treeScroll.rows(vertical, treeCount - treeCapacity);
            return true;
        }
        if (view == View.LIST && x >= listX && y >= listTop && y < listBottom) { page += vertical > 0 ? -1 : 1; refresh(); return true; }
        return true;
    }
}
