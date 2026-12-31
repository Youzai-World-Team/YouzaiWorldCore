package top.csituka.youzaiworldcore.client.screen.map;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.map.MapTexts;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.NonNull;

/** 地图内覆盖面板的控件容器；不创建 Screen，也不替换地图画布。 */
public abstract class MapOverlayPanel extends MapPanel {
    private final MdiIcon icon;
    protected final Font font = Minecraft.getInstance().font;
    protected final Component title;
    protected Component error = Component.empty();
    protected int panelX, panelY, panelWidth, panelHeight;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final YzuiRipple.Rebuild ripples = new YzuiRipple.Rebuild();

    protected MapOverlayPanel(YzWorldMapScreen owner, String title, MdiIcon icon, int preferredWidth) {
        super(owner, preferredWidth);
        this.title = MapTexts.text(title);
        this.icon = icon;
    }

    @Override protected void init() {
        clearWidgets();
        panelX = getRectangle().left(); panelWidth = getRectangle().width(); panelHeight = getRectangle().height();
        addRenderableWidget(sheetCloseButton());
        if (hasParent()) addRenderableWidget(sheetBackButton());
    }

    protected void clearWidgets() {
        clearFocus();
        ripples.capture(widgets);
        widgets.clear();
    }

    protected void clearFocus() {
        setFocused(null);
    }

    protected <T extends AbstractWidget> T addRenderableWidget(T widget) {
        ripples.restore(widget);
        widgets.add(widget);
        return widget;
    }

    protected void removeWidget(AbstractWidget widget) {
        if (getFocused() == widget)
            clearFocus();
        widgets.remove(widget);
    }

    protected TransparentButton button(int x, int y, int width, Component label, Runnable action) {
        return addRenderableWidget(new TransparentButton(x, y, Math.max(16, width), 22, label, action));
    }

    @SuppressWarnings("null")
    protected EditBox field(int x, int y, int width, String key, @NonNull String value, int limit,
            java.util.function.Consumer<String> changed) {
        @SuppressWarnings("null")
        EditBox box = key.equals("search") || key.endsWith("_search")
                ? new YzuiSearchBox(font, x, y, Math.max(24, width), 20, MapTexts.text(key))
                : new EditBox(font, x, y, Math.max(24, width), 20, MapTexts.text(key));
        box.setMaxLength(limit);
        box.setValue(value);
        box.setResponder(changed);
        return addRenderableWidget(box);
    }

    protected void label(GuiGraphicsExtractor g, Component text, int x, int y, int available) {
        YzuiTheme.label(g, font, text, x, y, available, YzuiTheme.text(), false);
    }

    protected void content(GuiGraphicsExtractor g, int mx, int my, float delta) {
    }

    protected int extraHeaderActions() { return hasParent() ? 1 : 0; }

    protected void renderError(GuiGraphicsExtractor g) {
        label(g, error, panelX + 12, panelY + panelHeight - 48, panelWidth - 24);
    }

    public void onClose() {
        goBack();
    }

    @SuppressWarnings("null")
    @Override
    public List<? extends GuiEventListener> children() {
        return List.copyOf(widgets);
    }

    @SuppressWarnings("null")
    @Override
    public NarrationPriority narrationPriority() {
        return getFocused() == null ? NarrationPriority.NONE : NarrationPriority.FOCUSED;
    }

    @SuppressWarnings("null")
    @Override
    public void updateNarration(@SuppressWarnings("null") NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, title);
        if (getFocused() instanceof NarratableEntry entry)
            entry.updateNarration(output.nest());
    }

    @Override
    public void extractRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g, int mx, int my, float delta) {
        ripples.finish();
        g.nextStratum();
        sheetHeader(g, icon, title, extraHeaderActions(), false);
        content(g, mx, my, delta);
        if (!error.getString().isEmpty())
            renderError(g);
        for (var widget : List.copyOf(widgets))
            widget.extractRenderState(g, mx, my, delta);
    }

    @Override
    public boolean keyPressed(@SuppressWarnings("null") KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
