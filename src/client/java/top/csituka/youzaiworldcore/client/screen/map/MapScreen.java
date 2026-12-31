package top.csituka.youzaiworldcore.client.screen.map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.input.KeyEvent;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import java.util.List;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 地图工具页的统一主题外壳；控件沿用 YZUI，窗口尺寸变化时重新布局。 */
@SuppressWarnings("null")
public abstract class MapScreen extends Screen {
    protected final Screen parent;
    private Sidebar sidebar;
    protected int panelX, panelY, panelWidth, panelHeight;
    protected Component error = Component.empty();

    protected MapScreen(Screen parent, String title) { super(MapTexts.text(title)); this.parent = parent; }

    @Override protected void init() {
        clearWidgets();
        if (sidebar != null) {
            var bounds = sidebar.getRectangle();
            panelX = bounds.left();
            panelY = 0;
            panelWidth = bounds.width();
            panelHeight = bounds.height();
            addRenderableWidget(sidebar.sheetCloseButton());
            addRenderableWidget(sidebar.sheetBackButton());
            return;
        }
        panelWidth = Math.max(160, Math.min(680, width - 16)); panelHeight = Math.max(140, height - 16);
        panelX = (width - panelWidth) / 2; panelY = 8;
    }

    protected TransparentButton button(int x, int y, int width, Component text, Runnable action) {
        return addRenderableWidget(new TransparentButton(x, y, Math.max(16, width), 22, text, action));
    }

    protected EditBox field(int x, int y, int width, String key, String value, int maxLength, java.util.function.Consumer<String> changed) {
        var box = new EditBox(font, x, y, Math.max(24, width), 20, MapTexts.text(key));
        box.setMaxLength(maxLength); box.setValue(value); box.setResponder(changed);
        return addRenderableWidget(box);
    }

    protected void label(GuiGraphicsExtractor g, Component text, int x, int y, int available) {
        YzuiTheme.label(g, font, text, x, y, available, YzuiTheme.text(), false);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        YzuiTheme.backdrop(g);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (sidebar != null) {
            g.nextStratum();
            sidebar.sheetHeader(g, sidebar.icon, title, 1, false);
        } else {
            YzuiDialog.surface(g, panelX, panelY, panelWidth, panelHeight);
            label(g, title, panelX + 14, panelY + 14, panelWidth - 28);
        }
        content(g, mouseX, mouseY, delta);
        if (!error.getString().isEmpty()) YzuiTheme.label(g, font, error, panelX + 12, panelY + panelHeight - 49,
                panelWidth - 24, YzuiTheme.error(), false);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    protected void content(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (sidebar != null) sidebar.goBack();
        else Minecraft.getInstance().gui.setScreen(parent);
    }

    protected final boolean inSidebar() { return sidebar != null; }

    /** 地图侧栏直接使用表单的控件树。由独立编辑器打开时仍可作为普通窗口使用。 */
    final void openFrom(MapPanel source, MdiIcon icon, int width) {
        if (source == null) {
            Minecraft.getInstance().gui.setScreen(this);
            return;
        }
        sidebar = new Sidebar(source.owner, icon, width);
        source.openChild(sidebar);
    }

    /** 地图持有焦点和输入分发，表单负责字段、验证与保存。 */
    private final class Sidebar extends MapPanel {
        private final MdiIcon icon;

        Sidebar(YzWorldMapScreen owner, MdiIcon icon, int width) {
            super(owner, width);
            this.icon = icon;
        }

        @Override protected void init() { MapScreen.this.init(); }
        @Override public List<? extends GuiEventListener> children() { return MapScreen.this.children(); }
        @Override public GuiEventListener getFocused() { return MapScreen.this.getFocused(); }
        @Override public void setFocused(GuiEventListener child) { MapScreen.this.setFocused(child); }
        @Override public NarrationPriority narrationPriority() {
            return getFocused() == null ? NarrationPriority.NONE : NarrationPriority.FOCUSED;
        }
        @Override public void updateNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, title);
            if (getFocused() instanceof NarratableEntry entry) entry.updateNarration(output.nest());
        }
        @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
            MapScreen.this.extractRenderState(g, x, y, delta);
        }
        @Override public boolean keyPressed(KeyEvent event) {
            if (!event.isEscape()) return super.keyPressed(event);
            goBack();
            return true;
        }
    }
}
