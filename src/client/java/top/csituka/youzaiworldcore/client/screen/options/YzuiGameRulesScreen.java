package top.csituka.youzaiworldcore.client.screen.options;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.options.InWorldGameRulesScreen;
import net.minecraft.client.gui.screens.worldselection.AbstractGameRulesScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.gamerules.GameRule;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 游戏规则使用独立布局，同时保留 InWorldGameRulesScreen 的协议身份。
 * 原版 ClientPacketListener 按此类型派发规则响应，因此不能把它包在普通 Screen 中。
 * 数值校验、只发送改动项、权限变化和放弃编辑确认继续由原版控制。
 */
@SuppressWarnings("null")
public final class YzuiGameRulesScreen extends InWorldGameRulesScreen implements YzuiSettingsPage {
    private final YzuiOptionsScreen parent;
    private final SettingsViewState viewState = new SettingsViewState();
    private SettingsFrame frame;
    private boolean installing;
    private boolean updatingPermissions;

    YzuiGameRulesScreen(YzuiOptionsScreen parent) {
        super(Minecraft.getInstance().getConnection(), ignored -> Minecraft.getInstance().gui.setScreen(parent),
                parent);
        this.parent = parent;
        DebugLogger.CLIENT.debug("YzuiSettings", "创建游戏规则编辑页面");
    }

    @Override
    public YzuiOptionsScreen settingsParent() {
        return parent;
    }

    @Override
    protected void init() {
        super.init();
        installFrame();
    }

    private void installFrame() {
        if (installing || doneButton == null)
            return;
        installing = true;
        try {
            AbstractWidget focused = SettingsWidgets.focused(this);
            String query = frame == null ? "" : frame.search.getValue();
            double scroll = frame == null ? 0 : frame.content.scrollAmount();
            if (frame != null)
                frame.content.rememberView();
            List<SettingsList.Row> rows = new ArrayList<>();
            if (ruleList == null) {
                rows.add(SettingsList.Row.text(YzuiOptionsScreen.text("rules.loading"), Component.empty()));
            } else {
                for (var entry : ruleList.children()) {
                    if (entry instanceof AbstractGameRulesScreen.CategoryRuleEntry) {
                        // 26.3 起分类标题放在 FocusableTextWidget 子控件中，不再是 label 字段。
                        Component heading = entry.children().stream().filter(AbstractWidget.class::isInstance)
                                .map(child -> ((AbstractWidget) child).getMessage()).findFirst()
                                .orElse(Component.empty());
                        rows.add(SettingsList.Row.heading(heading));
                        continue;
                    }
                    Component label = readLines(entry, "label");
                    Component description = readLines(entry, "tooltip");
                    AbstractWidget[] controls = entry.children().stream().filter(AbstractWidget.class::isInstance)
                            .map(AbstractWidget.class::cast).toArray(AbstractWidget[]::new);
                    for (AbstractWidget control : controls) {
                        if (!description.getString().isEmpty())
                            control.setTooltip(Tooltip.create(description));
                    }
                    rows.add(SettingsList.Row.controls(label, description, controls));
                }
            }
            clearFocus();
            clearWidgets();
            TransparentButton cancel = new TransparentButton(0, 0, 150, 24, Component.translatable("gui.cancel"),
                    this::onClose);
            frame = new SettingsFrame(this, rows, List.of(cancel, doneButton), this::addRenderableWidget, query, scroll,
                    true, null, viewState);
            frame.restoreFocus(focused);
        } finally {
            installing = false;
        }
    }

    private static Component readLines(Object entry, String field) {
        List<?> lines = SettingsWidgets.read(entry, field, List.class);
        StringBuilder text = new StringBuilder();
        for (Object line : lines) {
            if (!text.isEmpty())
                text.append('\n');
            text.append(SettingsWidgets.plainText((FormattedCharSequence) line));
        }
        return Component.literal(text.toString());
    }

    @Override
    protected void repositionElements() {
        if (frame == null)
            super.repositionElements();
        else
            installFrame();
    }

    @Override
    public void onGameRuleValuesUpdated(Map<ResourceKey<GameRule<?>>, String> values) {
        super.onGameRuleValuesUpdated(values);
        installFrame();
        DebugLogger.CLIENT.debug("YzuiSettings", "收到 {} 项服务端游戏规则", values.size());
    }

    @Override
    public void onGamemasterPermissionChanged(boolean value) {
        // 动画可能延迟切换屏幕，原版会向当前页再次转发权限事件，避免重复进入。
        if (updatingPermissions)
            return;
        updatingPermissions = true;
        try {
            super.onGamemasterPermissionChanged(value);
        } finally {
            updatingPermissions = false;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        frame.render(g);
        // 只绘制新列表和外壳注册的控件，原版规则列表保留为校验与提交模型。
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        frame.content.renderPopups(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return frame.content.popupClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (frame.content.popupKeyPressed(event))
            return true;
        if (event.isEscape() && !frame.search.getValue().isEmpty()) {
            frame.search.setValue("");
            return true;
        }
        return super.keyPressed(event);
    }
}
