package top.csituka.youzaiworldcore.client.screen.element;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.AdminMenuSession;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.config.LaowuMemeConfig;
import top.csituka.youzaiworldcore.event.ManagedEvent;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Change;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Query;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.SetChance;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.SetCooldown;
import top.csituka.youzaiworldcore.network.AdminEventRequestPayload.Toggle;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload;
import top.csituka.youzaiworldcore.network.AdminEventStatePayload.Result;
import top.csituka.youzaiworldcore.network.AdminMenuRequestPayload.Action;

/** 管理菜单内的全局事件页，按服务端确认显示开关与参数。 */
@SuppressWarnings("null")
public final class AdminEventMenuElements implements MenuElementGroup {
    private static final String TEXT = "screen.youzaiworldcore.admin_events.";
    private static final ManagedEvent[] EVENTS = ManagedEvent.values();
    private static final Component[] EVENT_LABELS = Arrays.stream(EVENTS)
            .map(event -> text(event.id())).toArray(Component[]::new);
    private static final Parameter[] PARAMETERS = Parameter.values();
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(15);
    private static final int GAP = 6;
    private static final int ROW_HEIGHT = 26;
    private static final int BUTTON_HEIGHT = 22;
    private static final int FORM_WIDTH = 460;
    private static final int FORM_ROW_HEIGHT = 38;
    private static final int INPUT_OFFSET = 13;

    private final AdminMenuSession admin;
    private final boolean parameters;
    private final EnumMap<Parameter, String> drafts = new EnumMap<>(Parameter.class);
    private final EnumMap<Parameter, String> confirmedValues = new EnumMap<>(Parameter.class);
    private AdminEventStatePayload state;
    private AdminEventRequestPayload pending;
    private long sentAt;
    private Component notice;
    private int page;
    private int slots;
    private int pages = 1;

    private enum Parameter {
        CHANCE("chance"), COOLDOWN("cooldown");

        private final String key;

        Parameter(String key) {
            this.key = key;
        }
    }

    public AdminEventMenuElements(AdminMenuSession admin) {
        this(admin, false);
    }

    private AdminEventMenuElements(AdminMenuSession admin, boolean parameters) {
        this.admin = admin;
        this.parameters = parameters;
    }

    @Override
    public String getTitleText() {
        return parameters ? I18n.get(TEXT + "parameters")
                : I18n.get("screen.youzaiworldcore.navigation.admin_events");
    }

    @Override
    public String getSubtitleText() {
        if (pending != null) {
            return I18n.get(AdminMenuSession.TEXT + "requesting");
        }
        if (notice != null) {
            return notice.getString();
        }
        return pages > 1 ? I18n.get(TEXT + "page", page + 1, pages) : null;
    }

    @Override
    public boolean isRoot() {
        return false;
    }

    @Override
    public void onShown() {
        state = null;
        pending = null;
        drafts.clear();
        confirmedValues.clear();
        query();
    }

    /** 开关及输入在服务端确认前保留原状态。 */
    public void tick() {
        if (pending != null && System.nanoTime() - sentAt >= TIMEOUT) {
            pending = null;
            notice = status("timeout");
        }
    }

    /** 只消费本页面发出的请求，保留未提交的另一项参数。 */
    public void applyState(AdminEventStatePayload response) {
        if (pending == null || !response.requestId().equals(pending.requestId())
                || !admin.allows(Action.EVENTS) || System.nanoTime() - sentAt >= TIMEOUT) {
            return;
        }
        Change change = pending.change();
        pending = null;
        if (response.result() == Result.DENIED) {
            state = null;
            drafts.clear();
            confirmedValues.clear();
            notice = status("denied");
            return;
        }
        if (parameters) {
            for (Parameter parameter : PARAMETERS) {
                String value = valueOf(parameter, response);
                if (state == null || draft(parameter).equals(confirmedValues.get(parameter))
                        || (response.result() == Result.SUCCESS && appliesTo(change, parameter))) {
                    drafts.put(parameter, value);
                }
                confirmedValues.put(parameter, value);
            }
        }
        state = response;
        notice = switch (response.result()) {
            case SUCCESS -> change instanceof Query ? null : text("saved");
            case INVALID -> text("invalid");
            case FAILED -> status("failed");
            case DENIED -> status("denied");
        };
    }

    @Override
    public List<AbstractWidget> createButtons(MenuScreen screen, int width, int height, float scale, float alpha) {
        var layout = new MenuLayout(width, height);
        List<AbstractWidget> buttons = parameters ? parameterButtons(layout) : eventButtons(screen, layout);
        for (AbstractWidget button : buttons) {
            button.setAlpha(alpha);
        }
        return buttons;
    }

    private List<AbstractWidget> eventButtons(MenuScreen screen, MenuLayout layout) {
        int rows = Math.max(1, (layout.contentHeight() - BUTTON_HEIGHT - GAP) / (ROW_HEIGHT + GAP));
        slots = Math.min(EVENTS.length, rows * 2);
        pages = (EVENTS.length + slots - 1) / slots;
        page = Math.min(page, pages - 1);
        int width = layout.contentWidth(628);
        int x = layout.left(628);
        int switchWidth = (width - GAP) / 2;
        int top = layout.centeredTop(((slots + 1) / 2) * (ROW_HEIGHT + GAP) + BUTTON_HEIGHT);
        List<AbstractWidget> buttons = new ArrayList<>();
        for (int index = 0; index < slots; index++) {
            int slot = index;
            var button = new CheckboxButton(x + (index % 2) * (switchWidth + GAP),
                    top + (index / 2) * (ROW_HEIGHT + GAP), switchWidth, ROW_HEIGHT, Component.empty(), false,
                    () -> toggle(slot)).setWrapMessage(true).setControlled(true);
            buttons.add(button);
        }
        int footer = top + ((slots + 1) / 2) * (ROW_HEIGHT + GAP);
        int buttonWidth = (width - GAP * 3) / 4;
        buttons.add(button(x, footer, buttonWidth, text("previous"), () -> changePage(-1)));
        buttons.add(button(x + (buttonWidth + GAP), footer, buttonWidth, text("next"), () -> changePage(1)));
        buttons.add(button(x + 2 * (buttonWidth + GAP), footer, buttonWidth, text("parameters"),
                () -> screen.switchTo(new AdminEventMenuElements(admin, true))));
        buttons.add(button(x + 3 * (buttonWidth + GAP), footer, buttonWidth, text("refresh"), this::query));
        return buttons;
    }

    private List<AbstractWidget> parameterButtons(MenuLayout layout) {
        int x = layout.left(FORM_WIDTH);
        int width = layout.contentWidth(FORM_WIDTH);
        int actionWidth = Math.min(92, width / 3);
        var font = Minecraft.getInstance().font;
        List<AbstractWidget> buttons = new ArrayList<>();
        for (Parameter parameter : PARAMETERS) {
            int y = parameterTop(layout, parameter) + INPUT_OFFSET;
            var input = new EditBox(font, x, y, width - actionWidth - GAP, BUTTON_HEIGHT, text(parameter.key));
            input.setMaxLength(parameter == Parameter.CHANCE ? 32 : 10);
            input.setTooltip(Tooltip.create(parameterHint(parameter)));
            input.setValue(draft(parameter));
            input.setResponder(value -> drafts.put(parameter, value));
            buttons.add(input);
            buttons.add(button(x + width - actionWidth, y, actionWidth, text("save"),
                    () -> save(parameter)));
        }
        buttons.add(button(x + width / 4, layout.centeredTop(BUTTON_HEIGHT), width / 2, text("refresh"), this::query));
        return buttons;
    }

    @Override
    public void updateButtons(List<AbstractWidget> buttons) {
        boolean ready = state != null && admin.allows(Action.EVENTS);
        boolean waiting = pending != null;
        if (parameters) {
            for (Parameter parameter : PARAMETERS) {
                int index = parameter.ordinal() * 2;
                var input = (EditBox) buttons.get(index);
                input.setVisible(ready);
                input.active = ready && !waiting;
                input.setEditable(input.active);
                if (ready && !input.getValue().equals(draft(parameter))) {
                    input.setValue(draft(parameter));
                }
                var save = buttons.get(index + 1);
                save.setVisible(ready);
                save.active = ready && !waiting && !draft(parameter).equals(confirmedValues.get(parameter));
            }
            var refresh = buttons.getLast();
            refresh.setVisible(!ready && canRequest());
            refresh.active = refresh.isVisible() && !waiting;
            return;
        }

        for (int slot = 0; slot < slots; slot++) {
            var checkbox = (CheckboxButton) buttons.get(slot);
            int index = page * slots + slot;
            checkbox.setVisible(ready && index < EVENTS.length);
            checkbox.active = checkbox.isVisible() && !waiting;
            if (checkbox.isVisible()) {
                ManagedEvent event = EVENTS[index];
                Component label = EVENT_LABELS[index];
                if (!label.equals(checkbox.getMessage())) {
                    checkbox.setMessage(label);
                    checkbox.setTooltip(Tooltip.create(label));
                }
                checkbox.setChecked(state.enabled(event));
            }
        }
        var previous = buttons.get(slots);
        var next = buttons.get(slots + 1);
        previous.setVisible(ready && pages > 1);
        next.setVisible(ready && pages > 1);
        previous.active = previous.isVisible() && page > 0;
        next.active = next.isVisible() && page + 1 < pages;
        var settings = buttons.get(slots + 2);
        settings.setVisible(ready);
        settings.active = ready && !waiting;
        var refresh = buttons.getLast();
        refresh.setVisible(canRequest());
        refresh.active = refresh.isVisible() && !waiting;
    }

    @Override
    public void renderCustomContent(GuiGraphicsExtractor graphics, int width, int height, float alpha,
            float xOffset, int mouseX, int mouseY) {
        if (!parameters || state == null || !admin.allows(Action.EVENTS)) {
            return;
        }
        var font = Minecraft.getInstance().font;
        var layout = new MenuLayout(width, height);
        for (Parameter parameter : PARAMETERS) {
            YzuiTheme.label(graphics, font, text(parameter.key), layout.left(FORM_WIDTH),
                    parameterTop(layout, parameter), layout.contentWidth(FORM_WIDTH), YzuiTheme.text(), false);
        }
    }

    private static int parameterTop(MenuLayout layout, Parameter parameter) {
        return layout.centeredTop(FORM_ROW_HEIGHT * PARAMETERS.length) + parameter.ordinal() * FORM_ROW_HEIGHT;
    }

    private void changePage(int offset) {
        page = Math.clamp(page + offset, 0, pages - 1);
        notice = null;
    }

    private void toggle(int slot) {
        int index = page * slots + slot;
        if (state != null && index < EVENTS.length) {
            ManagedEvent event = EVENTS[index];
            request(new Toggle(event, !state.enabled(event)));
        }
    }

    private void save(Parameter parameter) {
        if (state == null || pending != null) {
            return;
        }
        try {
            String value = draft(parameter).strip();
            if (parameter == Parameter.CHANCE) {
                var percentage = new BigDecimal(value.replace(',', '.'));
                if (percentage.signum() >= 0 && percentage.compareTo(BigDecimal.valueOf(100)) <= 0) {
                    request(new SetChance(percentage.movePointLeft(2).doubleValue()));
                    return;
                }
            } else {
                int seconds = Integer.parseInt(value);
                if (seconds >= LaowuMemeConfig.MIN_COOLDOWN_SECONDS) {
                    request(new SetCooldown(seconds));
                    return;
                }
            }
        } catch (IllegalArgumentException | ArithmeticException ignored) {
            // 无法转换为合法数值时就地提示，保留原输入。
        }
        notice = parameterHint(parameter);
    }

    private void query() {
        request(new Query());
    }

    private void request(Change change) {
        if (!canRequest()) {
            notice = text("unavailable");
        } else if (pending == null) {
            notice = null;
            pending = new AdminEventRequestPayload(UUID.randomUUID(), change);
            sentAt = System.nanoTime();
            ClientPlayNetworking.send(pending);
        }
    }

    private boolean canRequest() {
        return admin.allows(Action.EVENTS) && ClientPlayNetworking.canSend(AdminEventRequestPayload.ID);
    }

    private String draft(Parameter parameter) {
        return drafts.getOrDefault(parameter, "");
    }

    private static boolean appliesTo(Change change, Parameter parameter) {
        return switch (parameter) {
            case CHANCE -> change instanceof SetChance;
            case COOLDOWN -> change instanceof SetCooldown;
        };
    }

    private static String valueOf(Parameter parameter, AdminEventStatePayload state) {
        if (parameter == Parameter.COOLDOWN) {
            return Integer.toString(state.cooldownSeconds());
        }
        var percentage = BigDecimal.valueOf(state.chance()).movePointRight(2).stripTrailingZeros();
        return percentage.scale() > 16 ? percentage.toString() : percentage.toPlainString();
    }

    private static Component parameterHint(Parameter parameter) {
        return parameter == Parameter.CHANCE ? text("chance_range")
                : Component.translatable(TEXT + "cooldown_range", LaowuMemeConfig.MIN_COOLDOWN_SECONDS);
    }

    private static TransparentButton button(int x, int y, int width, Component label, Runnable action) {
        var button = new TransparentButton(x, y, width, BUTTON_HEIGHT, label, action);
        button.setTooltip(Tooltip.create(label));
        return button;
    }

    private static Component text(String key) {
        return Component.translatable(TEXT + key);
    }

    private static Component status(String key) {
        return Component.translatable(AdminMenuSession.TEXT + key);
    }
}
