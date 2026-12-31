package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiTheme.ButtonStyle;
import top.csituka.youzaiworldcore.client.screen.PermissionCommandDirectory.Branch;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload.Action;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload.Expiry;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Entry;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Result;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Target;

/** Shift+F 管理菜单内的玩家选择、权限列表、命令目录与逐条编辑。 */
@SuppressWarnings("null")
public final class PermissionEditorScreen extends Screen implements YzuiMenuScreen {
    private static final String TEXT = "screen.youzaiworldcore.permission_editor.";
    private static final int ROW = 24;
    private static final long TIMEOUT_NANOS = 15_000_000_000L;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm z")
            .withZone(ZoneId.systemDefault());

    private enum Page { PLAYERS, PERMISSIONS, EDIT, DIRECTORY, CHECK, REMOVE }

    private record Line(Component message, int y) {
    }

    private record DirectoryRow(Component label, Component tooltip, MdiIcon icon, int indent, boolean selected,
            Runnable choose) {
    }

    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private Page page = Page.PLAYERS;
    private Page directoryBack;
    private Branch expanded;
    private Target target;
    private Entry selected;
    private List<Entry> entries = List.of();
    private int offset;
    private int total;
    private int playerOffset;
    private int directoryOffset;
    private String playerInput = "";
    private String filterInput = "";
    private String filter = "";
    private String nodeInput = "";
    private String checkInput = "";
    private boolean allowed = true;
    private Expiry expiry = Expiry.PERMANENT;
    private PermissionEditorStatePayload verdict;
    private PermissionEditorRequestPayload pending;
    private long deadline;
    private Component notice;
    private EditBox textField;
    private Runnable submit;

    public PermissionEditorScreen(Screen parent) {
        super(text("title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        rebuild();
        if (page == Page.PERMISSIONS && pending == null) refreshEntries(offset);
    }

    private void rebuild() {
        clearWidgets();
        lines.clear();
        textField = null;
        submit = null;
        addRenderableWidget(new TransparentButton(left() + 8, top() + 8, 24, 24,
                Component.translatable("gui.back"), this::onClose).setStyle(ButtonStyle.TEXT)
                .setIcon(MdiIcon.CHEVRON_LEFT)).active = !waitingForWrite();
        addRenderableWidget(new MenuCloseButton(left() + panelWidth() - 36, top() + 6, this));
        switch (page) {
            case PLAYERS -> buildPlayers();
            case PERMISSIONS -> buildPermissions();
            case EDIT -> buildEdit();
            case DIRECTORY -> buildDirectory();
            case CHECK -> buildCheck();
            case REMOVE -> buildRemove();
        }
    }

    private void buildPlayers() {
        int searchWidth = Math.min(90, contentWidth() / 3);
        input(body(), contentWidth() - searchWidth - 4, "player_search", playerInput, 36, value -> playerInput = value);
        submit = () -> {
            if (!playerInput.isBlank()) find(playerInput);
        };
        button(right() - searchWidth, body(), searchWidth, text("find"), ButtonStyle.FILLED, submit);
        line(text("online_players"), body() + ROW + 2);

        var connection = minecraft.getConnection();
        var online = connection == null ? List.<com.mojang.authlib.GameProfile>of()
                : connection.getListedOnlinePlayers().stream().map(info -> info.getProfile())
                        .sorted(Comparator.comparing(com.mojang.authlib.GameProfile::name, String.CASE_INSENSITIVE_ORDER))
                        .toList();
        int start = body() + ROW + 16;
        int capacity = rows(start);
        playerOffset = clampOffset(playerOffset, online.size(), capacity);
        for (int i = playerOffset; i < Math.min(online.size(), playerOffset + capacity); i++) {
            var profile = online.get(i);
            var row = button(contentLeft(), start + (i - playerOffset) * ROW, contentWidth(),
                    Component.literal(profile.name()), ButtonStyle.TONAL, () -> find(profile.id().toString()));
            row.setTextLeftAligned(true);
            row.setTrailingIcon(MdiIcon.CHEVRON_RIGHT);
            row.setTooltip(Tooltip.create(Component.literal(profile.id().toString())));
        }
        if (online.isEmpty()) line(text("no_online"), start + 4);
        pageButtons(playerOffset, online.size(), capacity, next -> {
            playerOffset = next;
            rebuild();
        });
    }

    private void buildPermissions() {
        int buttonWidth = Math.min(80, contentWidth() / 3);
        input(body(), contentWidth() - buttonWidth - 4, "node_filter", filterInput,
                PermissionEditorRequestPayload.MAX_INPUT, value -> filterInput = value);
        submit = () -> {
            filter = filterInput.strip();
            pageRequest(0);
        };
        button(right() - buttonWidth, body(), buttonWidth, text("filter"), ButtonStyle.TONAL, submit);
        twoButtons(body() + ROW, text("add"), ButtonStyle.FILLED, () -> openEdit(null),
                text("check"), ButtonStyle.TONAL, () -> {
                    verdict = null;
                    checkInput = "";
                    show(Page.CHECK);
                });
        int start = entriesStart();
        for (int i = 0; i < Math.min(entries.size(), rows(start)); i++) {
            Entry entry = entries.get(i);
            Component state = value(entry.allowed()).copy().append(" · ").append(time(entry.expiry(), false));
            int tagWidth = Math.min(contentWidth() / 2, font.width(state) + 4);
            var row = button(contentLeft(), start + i * ROW, contentWidth(), Component.literal(entry.node()),
                    ButtonStyle.TONAL, () -> openEdit(entry));
            row.setTextLeftAligned(true);
            row.setTextInsets(8, tagWidth + 12);
            row.setTooltip(Tooltip.create(entryDetails(entry)));
        }
        if (entries.isEmpty() && pending == null) line(text(filter.isEmpty() ? "empty" : "no_matches"), start + 4);
        pageButtons(offset, total, rows(start), this::pageRequest);
    }

    private void buildEdit() {
        if (selected == null) {
            nodeWithDirectory(body(), nodeInput, value -> nodeInput = value);
        } else {
            line(Component.literal(selected.node()), body() + 6);
        }
        twoButtons(body() + ROW, text("allow"), allowed ? ButtonStyle.FILLED : ButtonStyle.TONAL, () -> {
            allowed = true;
            rebuild();
        }, text("deny"), allowed ? ButtonStyle.TONAL : ButtonStyle.DANGER, () -> {
            allowed = false;
            rebuild();
        });
        var length = button(contentLeft(), body() + 2 * ROW, contentWidth(),
                text("duration", expiryLabel(expiry)), ButtonStyle.TONAL, () -> {
                    Expiry[] options = Expiry.values();
                    expiry = options[(expiry.ordinal() + 1) % options.length];
                    if (expiry == Expiry.KEEP && selected == null) expiry = Expiry.PERMANENT;
                    rebuild();
                });
        length.setTrailingIcon(MdiIcon.REFRESH);
        length.setTooltip(Tooltip.create(text("duration_hint")));
        if (selected != null) {
            line(text("scope", scope(selected)).append("  ·  ").append(time(selected.expiry(), true)), body() + 3 * ROW + 3);
        } else {
            line(text("scope", text("global")), body() + 3 * ROW + 3);
        }
        submit = () -> {
            if (selected == null && nodeInput.isBlank()) {
                notice = text("result.invalid");
                return;
            }
            send(selected == null ? Action.ADD : Action.EDIT, nodeInput, 0, selected);
        };
        if (selected == null) {
            button(contentLeft(), footer(), contentWidth(), text("save"), ButtonStyle.FILLED, submit);
        } else {
            twoButtons(footer(), text("remove"), ButtonStyle.TONAL, () -> show(Page.REMOVE),
                    text("save"), ButtonStyle.FILLED, submit);
        }
    }

    private void buildDirectory() {
        List<DirectoryRow> directory = new ArrayList<>();
        String current = directoryBack == Page.EDIT ? nodeInput : checkInput;
        for (Branch branch : Branch.values()) {
            boolean open = expanded == branch;
            directory.add(new DirectoryRow(text("branch." + branch.label), null,
                    open ? MdiIcon.CHEVRON_DOWN : MdiIcon.CHEVRON_RIGHT, 0, open, () -> {
                expanded = open ? null : branch;
                rebuild();
            }));
            if (!open) continue;
            for (var command : branch.commands) {
                boolean chosen = current.equals(command.permission());
                directory.add(new DirectoryRow(text("command." + command.label()).append("  ·  " + command.command()),
                        Component.literal(command.command() + "\n" + command.permission()),
                        chosen ? MdiIcon.CHECK : MdiIcon.COMMAND, 12, chosen, () -> {
                            if (directoryBack == Page.EDIT) nodeInput = command.permission();
                            else checkInput = command.permission();
                            show(directoryBack);
                        }));
            }
        }
        int capacity = rows(body());
        directoryOffset = clampOffset(directoryOffset, directory.size(), capacity);
        for (int i = directoryOffset; i < Math.min(directory.size(), directoryOffset + capacity); i++) {
            DirectoryRow row = directory.get(i);
            var widget = button(contentLeft() + row.indent(), body() + (i - directoryOffset) * ROW,
                    contentWidth() - row.indent(), row.label(), row.selected() ? ButtonStyle.FILLED : ButtonStyle.TONAL,
                    row.choose()).setLeadingIcon(row.icon());
            widget.setTextLeftAligned(true);
            if (row.tooltip() != null) widget.setTooltip(Tooltip.create(row.tooltip()));
        }
        pageButtons(directoryOffset, directory.size(), capacity, next -> {
            directoryOffset = next;
            rebuild();
        });
    }

    private void buildCheck() {
        nodeWithDirectory(body(), checkInput, value -> {
            checkInput = value;
            verdict = null;
        });
        line(text(target.online() ? "live_context" : "offline_context"), body() + ROW + 3);
        if (verdict != null) {
            line(text("result." + verdict.result().name().toLowerCase(Locale.ROOT)), body() + 2 * ROW + 1);
            if (!verdict.entries().isEmpty()) {
                Entry match = verdict.entries().getFirst();
                line(text("matched", match.node()), body() + 2 * ROW + 14);
                line(text("scope", scope(match)), body() + 3 * ROW + 4);
            }
        }
        submit = () -> send(Action.CHECK, checkInput, 0, null);
        button(contentLeft(), footer(), contentWidth(), text("check_run"), ButtonStyle.FILLED, submit);
    }

    private void buildRemove() {
        line(text("remove_question"), body() + 4);
        line(Component.literal(selected.node()), body() + ROW);
        line(text("scope", scope(selected)).append("  ·  ").append(time(selected.expiry(), true)), body() + ROW * 2);
        twoButtons(footer(), Component.translatable("gui.cancel"), ButtonStyle.TONAL, () -> show(Page.EDIT),
                text("remove"), ButtonStyle.DANGER, () -> send(Action.REMOVE, "", 0, selected));
    }

    private void nodeWithDirectory(int y, String content, Consumer<String> write) {
        int directoryWidth = Math.min(129, contentWidth() / 2);
        input(y, contentWidth() - directoryWidth - 4, "node_input", content,
                PermissionEditorRequestPayload.MAX_INPUT, write);
        button(right() - directoryWidth, y, directoryWidth, text("directory"), ButtonStyle.TONAL, () -> {
            directoryBack = page;
            expanded = null;
            directoryOffset = 0;
            show(Page.DIRECTORY);
        });
    }

    private void openEdit(Entry entry) {
        selected = entry;
        nodeInput = entry == null ? "" : entry.node();
        allowed = entry == null || entry.allowed();
        expiry = entry == null ? Expiry.PERMANENT : Expiry.KEEP;
        show(Page.EDIT);
    }

    private void find(String query) {
        target = null;
        send(Action.FIND, query, 0, null);
    }

    private void pageRequest(int start) {
        notice = null;
        refreshEntries(start);
    }

    private void refreshEntries(int start) {
        send(Action.LIST, filter, start, null);
    }

    private void send(Action action, String input, int start, Entry entry) {
        if (pending != null) return;
        if (!ClientPlayNetworking.canSend(PermissionEditorRequestPayload.ID)) {
            notice = text("result.unavailable");
            return;
        }
        if (action != Action.LIST) notice = null;
        pending = new PermissionEditorRequestPayload(UUID.randomUUID(), action,
                Optional.ofNullable(target).map(Target::id), input, start, rows(entriesStart()),
                Optional.ofNullable(entry).map(Entry::id), allowed, expiry);
        deadline = System.nanoTime() + TIMEOUT_NANOS;
        ClientPlayNetworking.send(pending);
        rebuild();
    }

    /** 只接收当前活动请求的应答，避免离开、重开或切换玩家时串页。 */
    public void applyState(PermissionEditorStatePayload state) {
        if (pending == null || !pending.requestId().equals(state.requestId())) return;
        var request = pending;
        pending = null;
        state.target().ifPresent(value -> target = value);
        switch (state.result()) {
            case OK -> {
                if (request.action() == Action.FIND) {
                    entries = List.of();
                    total = 0;
                    offset = 0;
                    filterInput = "";
                    filter = "";
                    page = Page.PERMISSIONS;
                    refreshEntries(0);
                    return;
                }
                entries = state.entries();
                offset = state.offset();
                total = state.total();
                if (request.limit() != rows(entriesStart())) {
                    refreshEntries(offset);
                    return;
                }
            }
            case ALLOWED, BLOCKED, UNSET -> verdict = state;
            case SAVED, REMOVED, STALE -> {
                notice = resultText(state.result());
                page = Page.PERMISSIONS;
                refreshEntries(offset);
                return;
            }
            case DENIED, UNAVAILABLE -> {
                entries = List.of();
                target = null;
                selected = null;
                verdict = null;
                page = Page.PLAYERS;
                notice = resultText(state.result());
            }
            default -> notice = resultText(state.result());
        }
        rebuild();
    }

    @Override
    public void tick() {
        super.tick();
        if (pending != null && System.nanoTime() >= deadline) {
            boolean write = pending.action().writes();
            pending = null;
            notice = text(write ? "write_timeout" : "timeout");
            if (write) {
                page = Page.PERMISSIONS;
                refreshEntries(offset);
            }
            rebuild();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (pending == null && textField != null && textField.isFocused() && submit != null
                && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            submit.run();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return !waitingForWrite();
    }

    private boolean waitingForWrite() {
        return pending != null && pending.action().writes();
    }

    @Override
    public void onClose() {
        if (waitingForWrite()) return;
        pending = null;
        switch (page) {
            case PLAYERS -> GuiAnimationController.setScreenImmediately(minecraft.gui, parent);
            case PERMISSIONS -> {
                target = null;
                show(Page.PLAYERS);
            }
            case EDIT, CHECK -> show(Page.PERMISSIONS);
            case DIRECTORY -> show(directoryBack);
            case REMOVE -> show(Page.EDIT);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void show(Page next) {
        page = next;
        notice = null;
        rebuild();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        YzuiMenuPanel.card(graphics, left(), top(), panelWidth(), panelHeight());
        Component header = switch (page) {
            case PLAYERS -> title;
            case PERMISSIONS -> text("direct", target.name());
            case EDIT -> text(selected == null ? "add_for" : "edit_for", target.name());
            case DIRECTORY -> text("directory");
            case CHECK -> text("check_for", target.name());
            case REMOVE -> text("remove_for", target.name());
        };
        label(graphics, header, left() + 38, top() + 16, panelWidth() - 76, YzuiTheme.text());
        for (Line line : lines) {
            label(graphics, line.message(), contentLeft(), line.y(), contentWidth(), YzuiTheme.textMuted());
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (page == Page.PERMISSIONS) {
            for (int i = 0; i < Math.min(entries.size(), rows(entriesStart())); i++) {
                Entry entry = entries.get(i);
                Component state = value(entry.allowed()).copy().append(" · ").append(time(entry.expiry(), false));
                int tagWidth = Math.min(contentWidth() / 2, font.width(state) + 4);
                label(graphics, state, right() - tagWidth - 6, entriesStart() + i * ROW + 6,
                        tagWidth, entry.allowed() ? YzuiTheme.text() : YzuiTheme.warning());
            }
        }
        Component status = pending == null ? notice : text("loading");
        if (status != null) label(graphics, status, contentLeft(), footer() + 25, contentWidth(), YzuiTheme.textMuted());
    }

    private void line(Component message, int y) {
        lines.add(new Line(message, y));
    }

    private void label(GuiGraphicsExtractor graphics, Component message, int x, int y, int width, int color) {
        YzuiTheme.label(graphics, font, message, x, y, width, color, false);
    }

    private void input(int y, int width, String hint, String value, int limit, Consumer<String> changed) {
        EditBox box = hint.equals("node_input") ? new EditBox(font, contentLeft(), y, width, 20, text(hint))
                : new YzuiSearchBox(font, contentLeft(), y, width, 20, text(hint));
        box.setMaxLength(limit);
        box.setHint(text(hint));
        box.setValue(value);
        box.setEditable(pending == null);
        box.active = pending == null;
        box.setResponder(changed);
        textField = addRenderableWidget(box);
    }

    private TransparentButton button(int x, int y, int width, Component label, ButtonStyle style, Runnable action) {
        var button = addRenderableWidget(new TransparentButton(x, y, width, 20, label, action).setStyle(style));
        button.active = pending == null;
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    private void twoButtons(int y, Component a, ButtonStyle styleA, Runnable actionA,
            Component b, ButtonStyle styleB, Runnable actionB) {
        int half = (contentWidth() - 4) / 2;
        button(contentLeft(), y, half, a, styleA, actionA);
        button(contentLeft() + half + 4, y, contentWidth() - half - 4, b, styleB, actionB);
    }

    private void pageButtons(int offset, int total, int count, Consumer<Integer> turn) {
        if (total <= count) return;
        button(contentLeft(), footer(), 30, Component.translatable("gui.recipebook.previous_page"),
                ButtonStyle.TONAL, () -> turn.accept(offset - count)).setIcon(MdiIcon.CHEVRON_LEFT)
                .active = pending == null && offset > 0;
        button(right() - 30, footer(), 30, Component.translatable("gui.recipebook.next_page"),
                ButtonStyle.TONAL, () -> turn.accept(offset + count)).setIcon(MdiIcon.CHEVRON_RIGHT)
                .active = pending == null && offset + count < total;
        var counter = button(contentLeft() + 34, footer(), contentWidth() - 68,
                text("page", offset / count + 1, (total - 1) / count + 1), ButtonStyle.TEXT, () -> {});
        counter.active = false;
    }

    private int panelWidth() { return Math.min(548, width - 12); }
    private int panelHeight() { return Math.min(360, height - 12); }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }
    private int contentLeft() { return left() + 16; }
    private int contentWidth() { return panelWidth() - 32; }
    private int right() { return contentLeft() + contentWidth(); }
    private int body() { return top() + 42; }
    private int footer() { return top() + panelHeight() - 40; }
    private int entriesStart() { return body() + 2 * ROW; }

    private int rows(int start) {
        return Math.clamp((footer() - start) / ROW, 1, PermissionEditorRequestPayload.MAX_ROWS);
    }

    private static int clampOffset(int offset, int total, int count) {
        return Math.clamp(offset / count * count, 0, Math.max(0, total - 1) / count * count);
    }

    private static Component value(boolean allowed) { return text(allowed ? "allow" : "deny"); }
    private static Component scope(Entry entry) {
        return entry.contexts().isEmpty() ? text("global") : Component.literal(entry.contexts());
    }
    private static Component time(long expiry, boolean full) {
        if (expiry == 0) return text("expiry.permanent");
        return full ? Component.literal(DATE.format(Instant.ofEpochSecond(expiry))) : text("temporary");
    }

    private static Component entryDetails(Entry entry) {
        return Component.literal(entry.node() + "\n").append(value(entry.allowed())).append(" · ")
                .append(time(entry.expiry(), true)).append("\n").append(text("scope", scope(entry)));
    }

    private static Component expiryLabel(Expiry expiry) {
        return text("expiry." + expiry.name().toLowerCase(Locale.ROOT));
    }

    private static Component resultText(Result result) {
        return text("result." + result.name().toLowerCase(Locale.ROOT));
    }

    private static MutableComponent text(String key, Object... parameters) {
        return Component.translatable(TEXT + key, parameters);
    }
}
