package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.client.netmusic.MusicHudRenderer;
import top.csituka.youzaiworldcore.client.hud.ScoreboardSidebarRenderer;
import top.csituka.youzaiworldcore.client.hud.YzHudLayout;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer;
import top.csituka.youzaiworldcore.client.guidebook.GuideBookHud;
import top.csituka.youzaiworldcore.client.map.MapRenderer;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiTabBar;

/** YZHUD 布局编辑器：顶部调节所选组件，画布等比预览，保存前可取消全部修改。 */
@SuppressWarnings("null")
public final class YzHudSettingsScreen extends Screen {

    private static final String MODULE = "YzHudSettingsScreen";
    private static final int GAP = 4;
    private static final int ACTION_HEIGHT = 22;
    private final Screen parentScreen;
    private final YzHudSettings.Snapshot originalSettings;
    private YzuiTabBar tabs;
    private List<YzHudComponent> editable;
    private TransparentButton toggle;
    private final List<Adjustment> sliders = new ArrayList<>();
    private int toolbarX, toolbarWidth, toolbarBottom, footerY;
    private int viewportLeft, viewportTop, viewportWidth, viewportHeight;
    private int hudViewportWidth, hudViewportHeight;
    private float previewScale;
    private YzHudComponent selectedComponent = YzHudComponent.INVENTORY;
    private boolean scoreboardLocked;
    private boolean dragging;
    private double dragOffsetX, dragOffsetY;

    /** 进入时只保存一次快照，调整窗口尺寸不会覆盖取消时的恢复点。 */
    public YzHudSettingsScreen(Screen parentScreen) {
        super(Component.translatable("screen.youzaiworldcore.yzhud.title"));
        this.parentScreen = parentScreen;
        this.originalSettings = YzHudSettings.capture();
    }

    @Override
    protected void init() {
        dragging = false;
        sliders.clear();
        scoreboardLocked = !ScoreboardSidebarRenderer.isYzuiStyleEnabled();
        editable = Arrays.stream(YzHudComponent.values()).filter(c -> !isLocked(c)).toList();
        if (isLocked(selectedComponent)) selectedComponent = editable.getFirst();
        toolbarWidth = Math.max(1, Math.min(590, width - 2 * GAP));
        toolbarX = (width - toolbarWidth) / 2;
        int inset = toolbarX + 8;
        int inner = Math.max(1, toolbarWidth - 16);
        tabs = addRenderableWidget(new YzuiTabBar(inset, GAP, inner, getTitle(), editable.stream()
                .map(c -> (Component) Component.translatable("screen.youzaiworldcore.yzhud.component." + c.configPrefix()))
                .toList(), editable.indexOf(selectedComponent), i -> selectComponent(editable.get(i))));
        int padding = YzuiSlider.SIDE_PADDING;
        int columnGap = Math.clamp(inner / 25, 10, 22);
        int controlY = tabs.getBottom() + GAP + YzuiSlider.HEADER_HEIGHT;
        int controlHeight = height < 270 ? 18 : YzuiSlider.TRACK_AREA_HEIGHT;
        for (Setting setting : Setting.values()) {
            int i = setting.ordinal();
            int start = inset + i * (inner + columnGap) / 3;
            int end = inset + (i + 1) * (inner + columnGap) / 3 - columnGap;
            Adjustment slider = new Adjustment(start + padding, controlY, Math.max(1, end - start - 2 * padding),
                    controlHeight, setting);
            YzuiStyleOverride.set(slider, YzuiStyleOverride.STYLE_SETTINGS_SLIDER);
            sliders.add(addRenderableWidget(slider));
        }
        toolbarBottom = controlY + controlHeight + GAP;
        int buttonY = height - ACTION_HEIGHT - 2 * GAP;
        footerY = buttonY - font.lineHeight - 2 * GAP;
        int action = Math.max(1, Math.min(72, (inner - 3 * GAP) * 2 / 9));
        int toggleWidth = Math.max(1, Math.min(128, inner - 3 * (action + GAP)));
        toggle = addRenderableWidget(new TransparentButton(inset, buttonY, toggleWidth, ACTION_HEIGHT,
                enabledMessage(), () -> {
                    YzHudSettings.setEnabledPreview(selectedComponent, !YzHudSettings.isEnabled(selectedComponent));
                    refreshControls();
                }));
        int right = inset + inner;
        addRenderableWidget(new TransparentButton(right - 3 * action - 2 * GAP, buttonY, action, ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.yzhud.reset"), this::resetSettings)
                .setStyle(YzuiTheme.ButtonStyle.TEXT));
        addRenderableWidget(new TransparentButton(right - 2 * action - GAP, buttonY, action, ACTION_HEIGHT,
                Component.translatable("gui.cancel"), this::onClose).setStyle(YzuiTheme.ButtonStyle.TEXT));
        addRenderableWidget(new TransparentButton(right - action, buttonY, action, ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.yzhud.save"), this::saveAndClose)
                .setStyle(YzuiTheme.ButtonStyle.FILLED));
        refreshControls();
        calculateCanvas();
    }

    private void calculateCanvas() {
        var window = Minecraft.getInstance().getWindow();
        hudViewportWidth = Math.max(1, window.getGuiScaledWidth());
        hudViewportHeight = Math.max(1, window.getGuiScaledHeight());
        int available = Math.max(1, footerY - toolbarBottom - 4 * GAP);
        previewScale = Math.min(Math.max(1, width - 4 * GAP) / (float) hudViewportWidth,
                available / (float) hudViewportHeight);
        viewportWidth = Math.max(1, Math.round(hudViewportWidth * previewScale));
        viewportHeight = Math.max(1, Math.round(hudViewportHeight * previewScale));
        viewportLeft = (width - viewportWidth) / 2;
        viewportTop = (toolbarBottom + footerY - viewportHeight) / 2;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // 世界保持可见，工具栏和页脚不占用可拖拽区域。
        g.fill(0, 0, width, height, YzuiTheme.multiplyAlpha(YzuiTheme.scrim(), .65f));
        YzuiTheme.card(g, toolbarX, GAP, toolbarWidth, toolbarBottom - GAP);
        YzuiTheme.card(g, toolbarX, footerY, toolbarWidth, height - GAP - footerY);
        Component hint = Component.translatable(scoreboardLocked ? "screen.youzaiworldcore.yzhud.scoreboard_locked"
                : "screen.youzaiworldcore.options.hud.save_hint");
        YzuiTheme.label(g, font, hint, toolbarX + 8, footerY + GAP, toolbarWidth - 16, YzuiTheme.textMuted(), false);
        RoundedRect.panel(g, viewportLeft - 3, viewportTop - 3, viewportWidth + 6, viewportHeight + 6, 8, 8, 0,
                YzuiTheme.alpha(YzuiTheme.surface(), .24f));
        YzuiTheme.border(g, viewportLeft - 3, viewportTop - 3, viewportWidth + 6, viewportHeight + 6, 8,
                YzuiTheme.outlineVariant());
        g.enableScissor(viewportLeft, viewportTop, viewportLeft + viewportWidth, viewportTop + viewportHeight);
        try {
            YzHudComponent hovered = componentAt(mouseX, mouseY);
            for (var component : YzHudComponent.values()) {
                if (component != selectedComponent) drawComponent(g, component, hovered == component);
            }
            drawComponent(g, selectedComponent, true);
        } finally {
            g.disableScissor();
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawComponent(GuiGraphicsExtractor g, YzHudComponent component, boolean highlighted) {
        int x = componentPreviewX(component), y = componentPreviewY(component);
        int w = componentPreviewWidth(component), h = componentPreviewHeight(component);
        float scale = previewScale * YzHudLayout.componentScale(component);
        float opacity = YzHudSettings.getOpacity(component);
        if (isLocked(component)) opacity *= .35f;
        if (!YzHudSettings.isEnabled(component)) opacity *= .2f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        try {
            switch (component) {
                case INVENTORY, ARMOR, EFFECTS -> drawRows(g, component, opacity);
                case SCOREBOARD -> ScoreboardSidebarRenderer.preview(g, font, opacity);
                case MINIMAP -> MapRenderer.preview(g, opacity);
                case MUSIC -> MusicHudRenderer.preview(g, font, opacity);
                case GUIDE_BOOK -> GuideBookHud.preview(g, font, opacity);
                case CHAT -> YzuiChatRenderer.preview(g, font, opacity);
            }
        } finally {
            g.pose().popMatrix();
        }
        boolean selected = component == selectedComponent;
        int ink = selected || highlighted ? YzuiTheme.primary() : YzuiTheme.outlineVariant();
        float radius = Math.min(Math.min(w, h) / 2f, 10 * scale);
        RoundedRect.panel(g, x, y, w, h, radius, radius, selected ? 1.5f : 1,
                YzuiTheme.alpha(ink, selected ? 1f : highlighted ? .8f : .5f));
        if (selected && dragging) {
            int guide = YzuiTheme.alpha(ink, .65f);
            RoundedRect.pill(g, viewportLeft, y, viewportWidth, 1, guide);
            RoundedRect.pill(g, x, viewportTop, 1, viewportHeight, guide);
        }
    }

    private static void drawRows(GuiGraphicsExtractor g, YzHudComponent component, float opacity) {
        int w = YzHudLayout.componentWidth(component), h = YzHudLayout.componentHeight(component);
        YzuiTheme.hudCard(g, 0, 0, w, h, opacity);
        int padding = YzHudLayout.PADDING;
        int cell = YzHudLayout.CELL;
        int rowHeight = component == YzHudComponent.EFFECTS ? YzHudLayout.EFFECT_HEIGHT : cell;
        int ink = YzuiTheme.alpha(YzuiTheme.textMuted(), .35f * opacity);
        for (int y = padding; y + rowHeight <= h - padding; y += rowHeight + YzHudLayout.GAP) {
            if (component == YzHudComponent.EFFECTS) {
                YzuiTheme.hudListRow(g, padding, y, w - padding * 2, rowHeight,
                        y == padding, y + rowHeight == h - padding, opacity);
                RoundedRect.pill(g, padding + 5, y + (rowHeight - 12) / 2f, 12, 12, ink);
                RoundedRect.pill(g, padding + rowHeight + YzHudLayout.TEXT_GAP, y + 6, 56, 3, ink);
                RoundedRect.pill(g, padding + rowHeight + YzHudLayout.TEXT_GAP, y + 15, 28, 2, ink);
            } else if (component == YzHudComponent.ARMOR) {
                YzuiTheme.hudCell(g, padding, y, cell, opacity);
                RoundedRect.pill(g, padding + cell + YzHudLayout.TEXT_GAP, y + cell / 2 - 2, 18, 4, ink);
            } else {
                for (int j = 0; j < YzHudLayout.COLUMNS; j++)
                    YzuiTheme.hudCell(g, padding + j * (cell + YzHudLayout.GAP), y, cell, opacity);
            }
        }
    }

    private int componentPreviewX(YzHudComponent component) {
        return viewportLeft + Math.round(YzHudLayout.componentLeft(component, hudViewportWidth) * previewScale);
    }

    private int componentPreviewY(YzHudComponent component) {
        return viewportTop + Math.round(YzHudLayout.componentTop(component, hudViewportHeight) * previewScale);
    }

    private int componentPreviewWidth(YzHudComponent component) {
        return Math.max(1, Math.round(YzHudLayout.scaledWidth(component) * previewScale));
    }

    private int componentPreviewHeight(YzHudComponent component) {
        return Math.max(1, Math.round(YzHudLayout.scaledHeight(component) * previewScale));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (super.mouseClicked(event, isActuallyClick)) return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        YzHudComponent component = componentAt(event.x(), event.y());
        if (component != null) {
            setFocused(null);
            selectComponent(component);
            dragging = true;
            dragOffsetX = event.x() - componentPreviewX(component);
            dragOffsetY = event.y() - componentPreviewY(component);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (!dragging || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseDragged(event, dragX, dragY);
        }

        double targetLeft = (event.x() - dragOffsetX - viewportLeft) / previewScale;
        double targetTop = (event.y() - dragOffsetY - viewportTop) / previewScale;
        YzHudSettings.setPositionPreview(
                selectedComponent,
                YzHudLayout.positionXFromLeft(selectedComponent, hudViewportWidth,
                        YzHudLayout.scaledWidth(selectedComponent), targetLeft),
                YzHudLayout.positionYFromTop(selectedComponent, hudViewportHeight,
                        YzHudLayout.scaledHeight(selectedComponent), targetTop));
        if (YzHudSettings.isScaleLocked(selectedComponent)) {
            YzHudSettings.setLockedPositionPreview(selectedComponent, targetLeft, targetTop);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private YzHudComponent componentAt(double mouseX, double mouseY) {
        if (mouseX < viewportLeft || mouseX >= viewportLeft + viewportWidth || mouseY < viewportTop || mouseY >= viewportTop + viewportHeight) return null;
        if (!isLocked(selectedComponent) && contains(selectedComponent, mouseX, mouseY)) {
            return selectedComponent;
        }
        YzHudComponent[] components = YzHudComponent.values();
        for (int i = components.length - 1; i >= 0; i--) {
            if (components[i] != selectedComponent
                    && !isLocked(components[i])
                    && contains(components[i], mouseX, mouseY)) {
                return components[i];
            }
        }
        return null;
    }

    /** @return 指定组件当前是否锁定位置（不可选中、不可拖拽） */
    private boolean isLocked(YzHudComponent component) {
        return component == YzHudComponent.SCOREBOARD && scoreboardLocked;
    }

    private boolean contains(YzHudComponent component, double x, double y) {
        int left = componentPreviewX(component);
        int top = componentPreviewY(component);
        return x >= left && x < left + componentPreviewWidth(component)
                && y >= top && y < top + componentPreviewHeight(component);
    }

    private void selectComponent(YzHudComponent component) {
        if (isLocked(component)) {
            return;
        }
        selectedComponent = component;
        tabs.setSelected(editable.indexOf(component));
        refreshControls();
    }

    private void refreshControls() {
        toggle.setMessage(enabledMessage());
        toggle.setStyle(YzHudSettings.isEnabled(selectedComponent) ? YzuiTheme.ButtonStyle.TONAL : YzuiTheme.ButtonStyle.TEXT);
        sliders.forEach(Adjustment::sync);
    }

    private void resetSettings() {
        YzHudSettings.resetPreview();
        refreshControls();
        DebugLogger.CLIENT.debug(MODULE, "YZHUD 预览设置已恢复默认值");
    }

    private Component enabledMessage() {
        return Component.translatable(YzHudSettings.isEnabled(selectedComponent)
                ? "screen.youzaiworldcore.yzhud.enabled_on"
                : "screen.youzaiworldcore.yzhud.enabled_off");
    }

    private void saveAndClose() {
        YzHudSettings.save();
        Minecraft.getInstance().gui.setScreen(parentScreen);
    }

    @Override
    public void onClose() {
        YzHudSettings.restore(originalSettings);
        Minecraft.getInstance().gui.setScreen(parentScreen);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) { onClose(); return true; }
        if (super.keyPressed(event)) return true;
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            saveAndClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private enum Setting { GLOBAL, SCALE, OPACITY }

    /** 仅用户操作写入预览；切页同步读数时不会触发组件的像素锁定。 */
    private final class Adjustment extends AbstractSliderButton {
        private final Setting setting;

        private Adjustment(int x, int y, int w, int h, Setting setting) {
            super(x, y, w, h, Component.empty(), 0);
            this.setting = setting;
        }

        private void sync() {
            value = switch (setting) {
                case GLOBAL -> YzHudSettings.getGlobalOpacity();
                case SCALE -> {
                    double scale = YzHudSettings.isScaleLocked(selectedComponent)
                            ? YzHudSettings.getConfiguredScale(selectedComponent) : YzHudLayout.componentScale(selectedComponent);
                    yield Math.clamp((scale - .25) / 3.75, 0, 1);
                }
                case OPACITY -> YzHudSettings.getComponentOpacity(selectedComponent);
            };
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(switch (setting) {
                case GLOBAL -> Component.translatable("screen.youzaiworldcore.yzhud.opacity", Math.round(value * 100));
                case SCALE -> Component.translatable("screen.youzaiworldcore.yzhud.scale",
                        String.format(java.util.Locale.ROOT, "%.2f", .25 + value * 3.75));
                case OPACITY -> Component.translatable("screen.youzaiworldcore.yzhud.component_opacity", Math.round(value * 100));
            });
        }

        @Override
        protected void applyValue() {
            switch (setting) {
                case GLOBAL -> YzHudSettings.setOpacityPreview(value);
                case SCALE -> YzHudSettings.setScalePreview(selectedComponent, .25 + value * 3.75);
                case OPACITY -> YzHudSettings.setComponentOpacityPreview(selectedComponent, value);
            }
        }
    }
}
