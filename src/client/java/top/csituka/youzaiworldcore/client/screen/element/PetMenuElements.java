package top.csituka.youzaiworldcore.client.screen.element;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiScrollButton;
import top.csituka.youzaiworldcore.network.PetMenuRequestPayload;
import top.csituka.youzaiworldcore.network.PetMenuStatePayload;
import top.csituka.youzaiworldcore.network.PetMenuStatePayload.Entry;
import top.csituka.youzaiworldcore.pet.PetEntry;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** Shift+F 宠物管理子页。仅在进入时读取列表，各项操作以服务端返回的宠物快照为准。 */
@SuppressWarnings("null")
public final class PetMenuElements implements MenuElementGroup, YzuiScroll.Area {
    private static final int MAX_WIDTH = 640, MAX_ROWS = 10;
    private static final int ROW_STEP = 32, ROW_HEIGHT = 30, BUTTON_HEIGHT = 24, GAP = 6;
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(15);
    private static long sequence;

    private final YzuiScroll scroll = new YzuiScroll();
    private final List<PetRow> rows = new ArrayList<>();
    private final TransparentButton[] modeButtons = new TransparentButton[4];
    private List<Entry> pets = List.of();
    private Entry selected;
    private Component status = text("loading");
    private PetMenuRequestPayload pending;
    private long sentAt;
    private Object connection;

    private MenuLayout.Rect list;
    private int capacity;
    private EditBox nameInput;
    private TransparentButton rename, highlight, refresh;

    @Override public boolean isRoot() { return false; }
    @Override public String getTitleText() { return text("title").getString(); }
    @Override public String getSubtitleText() { return pets.isEmpty() ? null : status.getString(); }

    @Override
    public void onShown() {
        request("list", "");
    }

    @Override
    public void onHidden(MenuScreen screen) {
        pending = null;
    }

    @Override
    public void tick() {
        if (connection != null && connection != Minecraft.getInstance().getConnection()) {
            connection = null;
            pets = List.of();
            selected = null;
            nameInput.setValue("");
        } else if (pending == null || System.nanoTime() - sentAt < TIMEOUT) {
            return;
        }
        pending = null;
        status = text("timeout");
        syncControls();
    }

    private void request(String action, String value) {
        boolean query = "list".equals(action);
        tick();
        if (pending != null || !query && selected == null) return;
        var client = Minecraft.getInstance();
        if (client.getConnection() == null || !ClientPlayNetworking.canSend(PetMenuRequestPayload.ID)) {
            status = text("failed");
        } else {
            connection = client.getConnection();
            pending = new PetMenuRequestPayload(++sequence, action, query ? "" : selected.id(), value);
            sentAt = System.nanoTime();
            status = text("loading");
            ClientPlayNetworking.send(pending);
            DebugLogger.CLIENT.debug("PetMenu", "请求宠物操作：{}", action);
        }
        syncControls();
    }

    /** 离开、换服、超时或重进后，旧请求都不能覆盖当前页。 */
    public void applyState(PetMenuStatePayload result, Object source) {
        if (pending == null || source != connection || source != Minecraft.getInstance().getConnection()
                || pending.requestId() != result.requestId() || System.nanoTime() - sentAt >= TIMEOUT) return;
        boolean renamed = result.success() && "rename".equals(pending.action());
        pending = null;
        pets = result.pets();
        if (selected != null) {
            boolean edited = !nameInput.getValue().equals(selected.name());
            String id = selected.id();
            selected = pets.stream().filter(pet -> pet.id().equals(id)).findFirst().orElse(null);
            if (selected == null || renamed || !edited)
                nameInput.setValue(selected == null ? "" : selected.name());
        }
        status = result.message().getString().isBlank() ? selectionStatus() : result.message();
        syncControls();
    }

    private Component selectionStatus() {
        if (selected != null) return Component.literal(selected.name() + " · " + selected.id());
        return text(pets.isEmpty() ? "empty" : "ready");
    }

    private void select(int slot) {
        Entry pet = rows.get(slot).pet;
        if (pet == null || pet == selected || pending != null) return;
        selected = pet;
        nameInput.setValue(pet.name());
        status = selectionStatus();
        syncControls();
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        var layout = new MenuLayout(width, height);
        int footer = 2 * (BUTTON_HEIGHT + GAP);
        capacity = Math.clamp((layout.contentHeight() - footer) / ROW_STEP, 1, MAX_ROWS);
        int listHeight = capacity * ROW_STEP;
        list = new MenuLayout.Rect(layout.left(MAX_WIDTH), layout.centeredTop(listHeight + footer),
                layout.contentWidth(MAX_WIDTH), listHeight);
        // 固定槽位让重排前后的输入框焦点索引一致。额外一行用于滚动时露出的半行。
        rows.clear();
        for (int slot = 0; slot <= MAX_ROWS; slot++) rows.add(new PetRow(slot));
        List<AbstractWidget> buttons = new ArrayList<>(rows);
        int y = list.bottom() + GAP;
        int actionWidth = Math.min(80, list.width() / 5);
        int inputWidth = list.width() - 2 * actionWidth - BUTTON_HEIGHT - 3 * GAP;
        String draft = nameInput == null ? "" : nameInput.getValue();
        nameInput = new EditBox(Minecraft.getInstance().font, list.x(), y, inputWidth, BUTTON_HEIGHT, text("name"));
        nameInput.setMaxLength(PetEntry.MAX_DISPLAY_NAME_LENGTH);
        nameInput.setHint(text("name"));
        nameInput.setValue(draft);
        rename = new TransparentButton(nameInput.getRight() + GAP, y, actionWidth, BUTTON_HEIGHT,
                text("rename"), () -> request("rename", nameInput.getValue()));
        highlight = new TransparentButton(rename.getRight() + GAP, y, actionWidth, BUTTON_HEIGHT,
                text("highlight"), () -> request("highlight", ""));
        refresh = new TransparentButton(list.right() - BUTTON_HEIGHT, y, BUTTON_HEIGHT, BUTTON_HEIGHT,
                text("refresh"), () -> request("list", "")).setIcon(MdiIcon.REFRESH);
        buttons.addAll(List.of(nameInput, rename, highlight, refresh));
        for (int i = 0; i < modeButtons.length; i++) {
            int slot = i;
            modeButtons[i] = new TransparentButton(0, 0, 1, BUTTON_HEIGHT, Component.empty(),
                    () -> request("mode", selected.availableModes().get(slot)));
            buttons.add(modeButtons[i]);
        }
        syncControls();
        return buttons;
    }

    private void syncControls() {
        boolean ready = pending == null;
        refresh.active = ready;
        refresh.setPosition(pets.isEmpty() ? list.x() + (list.width() - BUTTON_HEIGHT) / 2 : list.right() - BUTTON_HEIGHT,
                pets.isEmpty() ? list.y() + list.height() / 2 + GAP : nameInput.getY());
        nameInput.visible = rename.visible = highlight.visible = !pets.isEmpty();
        nameInput.active = rename.active = highlight.active = ready && selected != null;
        nameInput.setEditable(nameInput.active);
        if (selected == null) nameInput.setFocused(false);
        List<String> modes = selected == null ? List.of() : selected.availableModes();
        for (int i = 0; i < modeButtons.length; i++) {
            var button = modeButtons[i];
            button.visible = i < modes.size();
            button.active = ready && button.visible && !modes.get(i).equals(selected.selectedMode());
            if (!button.visible) {
                button.setFocused(false);
                continue;
            }
            int x = list.x() + i * (list.width() + GAP) / modes.size();
            int right = list.x() + (i + 1) * (list.width() + GAP) / modes.size() - GAP;
            button.setRectangle(right - x, BUTTON_HEIGHT, x, nameInput.getBottom() + GAP);
            button.setMessage(text(modes.get(i)));
            button.setLeadingIcon(modes.get(i).equals(selected.selectedMode()) ? MdiIcon.CHECK : null);
        }
        youzaiworldcore$advanceScroll();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double wheel) {
        if (x < list.x() || x >= list.right() || y < list.y() || y >= list.bottom()) return false;
        scroll.rows(wheel, pets.size() - capacity);
        return true;
    }

    @Override
    public void youzaiworldcore$advanceScroll() {
        scroll.sample(pets.size() - capacity);
        int first = scroll.rowAt(0, ROW_STEP);
        for (int slot = 0; slot < rows.size(); slot++) rows.get(slot).bind(first + slot);
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor g, int width, int height, float alpha, float xOffset,
            int mouseX, int mouseY) {
        if (pets.isEmpty()) {
            var font = Minecraft.getInstance().font;
            YzuiTheme.label(g, font, status, list.x(), refresh.getY() - font.lineHeight - GAP * 2,
                    list.width(), YzuiTheme.textMuted(), true);
        }
    }

    /** 可见行复用菜单按钮的键盘、点击和裁剪逻辑，滚出视口后不参与命中。 */
    private final class PetRow extends YzuiScrollButton {
        private Entry pet;
        private Component name, id, detail;
        private YzuiListRow shape;

        PetRow(int slot) {
            super(list.x(), list.y(), list.width(), ROW_HEIGHT, Component.empty(),
                    () -> select(slot), list.y(), list.bottom());
        }

        void bind(int index) {
            positionRow(list.y() + index * ROW_STEP - scroll.pixels(ROW_STEP));
            visible &= index < pets.size();
            active = visible && pending == null;
            if (!visible) {
                setFocused(false);
                return;
            }
            shape = YzuiListRow.vertical(index == 0, index == pets.size() - 1);
            if (pet == pets.get(index)) return;
            pet = pets.get(index);
            name = Component.literal(pet.name());
            id = Component.literal(pet.id());
            String mode = pet.selectedMode();
            detail = pet.hasCombatMode() ? text(mode) : Component.translatable(pet.speciesKey())
                    .append(mode.isEmpty() ? "" : " · " + text(mode).getString());
            setMessage(name.copy().append(" · ").append(id).append(" · ").append(detail));
            setRippleKey(pet);
        }

        @Override
        protected void drawRow(GuiGraphicsExtractor g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            shape.draw(g, x, y, w, ROW_HEIGHT, active && isMouseOver(mx, my) ? 1f : 0f,
                    active && isFocused(), pet == selected, 1f);
            YzuiRipple.draw(g, this, x, y, w, ROW_HEIGHT, shape.topLeft(), shape.topRight(),
                    shape.bottomLeft(), shape.bottomRight(), YzuiTheme.text(), 1f);
            var font = Minecraft.getInstance().font;
            int detailWidth = Math.min(w / 2, font.width(detail));
            int labelWidth = w - detailWidth - 24;
            YzuiTheme.label(g, font, name, x + 8, y + 4, labelWidth, YzuiTheme.text(), false);
            YzuiTheme.label(g, font, id, x + 8, y + 17, labelWidth, YzuiTheme.textMuted(), false);
            YzuiTheme.label(g, font, detail, getRight() - detailWidth - 8, y + (ROW_HEIGHT - font.lineHeight) / 2,
                    detailWidth, YzuiTheme.textMuted(), false);
        }
    }

    private static Component text(String key) {
        return Component.translatable("screen.youzaiworldcore.pets." + key);
    }
}
