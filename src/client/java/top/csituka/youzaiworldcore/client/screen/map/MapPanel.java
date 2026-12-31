package top.csituka.youzaiworldcore.client.screen.map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.AbstractContainerEventHandler;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 地图画布内的右侧栏，采用 PicPony 助手的贴边表面与固定标题栏。 */
@SuppressWarnings("null")
abstract class MapPanel extends AbstractContainerEventHandler implements Renderable, NarratableEntry {
    static final int STANDARD = 224, WIDE = 280, TWO_COLUMNS = 480;
    private static final int RADIUS = 14, SKIRT = 12;
    protected final YzWorldMapScreen owner;

    private final int preferredWidth;
    private final YzuiHover divider = new YzuiHover();
    private ScreenRectangle bounds;
    private MapPanel parent;

    MapPanel(YzWorldMapScreen owner, int preferredWidth) {
        this.owner = owner;
        this.preferredWidth = preferredWidth;
    }

    /** 侧栏的控件、绘制和命中共用同一个停靠区域。 */
    final void layout(int screenWidth, int screenHeight) {
        int w = sheetWidth(screenWidth, preferredWidth);
        bounds = new ScreenRectangle(screenWidth - w, 0, w, screenHeight);
        setDragging(false);
        init();
    }

    protected abstract void init();

    @Override public final ScreenRectangle getRectangle() { return bounds; }

    @Override public final boolean isMouseOver(double x, double y) {
        return x >= bounds.left() && x < bounds.left() + bounds.width() && y >= 0 && y < bounds.height();
    }

    void tick() { }

    /** 子页仅替换侧栏内容，父页保留原来的控件、滚动位置和筛选条件。 */
    final void openChild(MapPanel child) {
        child.parent = this;
        owner.changePanel(this, child);
    }

    final boolean hasParent() { return parent != null; }

    final void goBack() {
        // 在详情中删除路径点后跳过已失效的操作页，直接翻回列表。
        while (parent != null && !parent.canResume()) parent = parent.parent;
        if (parent == null) owner.closePanel(this);
        else owner.changePanel(this, parent);
    }

    boolean canResume() { return true; }

    /** 页面不再接收输入时收起临时控件并提交已编辑的设置。 */
    protected void leave() { }

    /** 只在窗口重排过或首次打开时重新创建控件。 */
    final void resume(int width, int height) {
        if (bounds == null || bounds.left() + bounds.width() != width || bounds.height() != height)
            layout(width, height);
        else onReturned();
    }

    /** 返回时只同步子页可能改变的数据。 */
    void onReturned() { }

    final boolean returningTo(MapPanel page) { return parent == page; }

    final TransparentButton sheetBackButton() {
        var label = Component.translatable("gui.back");
        var button = new TransparentButton(bounds.left() + bounds.width() - 50, 6, 20, 20, label, this::goBack);
        button.setTooltip(Tooltip.create(label));
        return button.setIcon(MdiIcon.CHEVRON_LEFT).setStyle(YzuiTheme.ButtonStyle.TEXT);
    }

    /** 窄窗口保留一条可点击的遮罩，双列路径点管理器仍能并排展示分组和列表。 */
    static int sheetWidth(int screenWidth, int preferred) {
        return Math.max(1, Math.min(screenWidth - 16, preferred));
    }

    /** 右边延伸一小段同色底板，弹簧略微越过停靠位置时不会露出地图。 */
    final void sheetSurface(GuiGraphicsExtractor g, int w) {
        int left = bounds.left() + bounds.width() - w, h = bounds.height();
        float shadow = YzuiTheme.light() ? 0.05f : 0.10f;
        for (int spread = 2; spread >= 1; spread--) {
            RoundedRect.panel(g, left - spread, 0.5f - spread, w + 2 * spread, h + 2 * spread,
                    RADIUS + spread, 0, RADIUS + spread, 0, 0, YzuiTheme.alpha(0, shadow * (3 - spread)));
        }
        RoundedRect.panel(g, left, 0, w + SKIRT, h, RADIUS, 0, RADIUS, 0, 0, YzuiTheme.alpha(YzuiTheme.surfaceLow(), 1));
    }

    final TransparentButton sheetCloseButton() {
        var label = Component.translatable("screen.youzaiworldcore.account_management.button_close");
        var button = new TransparentButton(bounds.left() + bounds.width() - 26, 6, 20, 20, label, () -> owner.closePanel(this));
        return button.setIcon(MdiIcon.CLOSE).setStyle(YzuiTheme.ButtonStyle.TEXT);
    }

    /** 标题栏左侧为功能徽标，子页在关闭键旁保留返回键。 */
    final void sheetHeader(GuiGraphicsExtractor g, MdiIcon icon, Component title, int extraActions, boolean divided) {
        var font = Minecraft.getInstance().font;
        int left = bounds.left();
        RoundedRect.pill(g, left + 10, 6, 20, 20, YzuiTheme.primaryContainer());
        icon.renderCentered(g, left + 10, 6, 20, 20, YzuiTheme.onPrimaryContainer());
        YzuiTheme.label(g, font, title, left + 36, (32 - font.lineHeight) / 2,
                bounds.width() - 66 - extraActions * 24, YzuiTheme.text(), false);
        sheetDivider(g, divided);
    }

    final void sheetDivider(GuiGraphicsExtractor g, boolean scrolled) {
        float opacity = divider.sample(scrolled);
        if (opacity > 0) g.fill(bounds.left(), 31, bounds.left() + bounds.width(), 32,
                YzuiTheme.multiplyAlpha(YzuiTheme.outlineVariant(), opacity));
    }
}
