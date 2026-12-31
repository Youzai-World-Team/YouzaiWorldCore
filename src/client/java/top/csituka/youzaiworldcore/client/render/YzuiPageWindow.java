package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 翻页时固定在屏幕上的可见范围；静止布局和控件命中仍使用原内容列。 */
public record YzuiPageWindow(int left, int right, int fade, int travel) {
    // picpony-front 的 columnWindow：先保留 24 px，再用最多 96 px 渐隐，折合一半 GUI 单位。
    private static final int CLEAR = 12, FADE = 48, MIN_FADE = 16, GAP = 48;

    /** 宽屏取内容列加两侧留白，极窄窗口沿用整屏行程，并将渐隐缩至实际可用的边距。 */
    public static YzuiPageWindow around(int x, int width, int screenWidth) {
        int room = Math.max(0, Math.min(x, screenWidth - x - width));
        int fade = Math.min(FADE, room - CLEAR);
        if (fade < MIN_FADE)
            return new YzuiPageWindow(0, screenWidth, Math.min(MIN_FADE, room), screenWidth + GAP);
        int reach = CLEAR + fade;
        return new YzuiPageWindow(x - reach, x + width + reach, fade, width + 2 * reach);
    }

    /** 纵向翻页只在正文上下渐隐，固定的导航和播放栏不参与合成。 */
    public static YzuiPageWindow vertical(int left, int right, int height) {
        height = Math.max(0, height);
        return new YzuiPageWindow(left, right, Math.min(FADE, height / 5), height);
    }

    /** 两端渐隐随离开起点和靠近终点的距离收窄，静止时完整显示首尾控件。 */
    public void drawVertical(GuiGraphicsExtractor g, int top, float offset, Runnable pages) {
        float distance = Math.abs(offset);
        int edge = Math.clamp(Math.round(Math.min(distance, travel - distance)), 0, fade);
        clip(g, top, top + travel);
        try {
            composite(g, 0, edge, edge, pages);
        } finally {
            g.disableScissor();
        }
    }

    /** 原版提取器在同一裁剪区域的两端各记录一次边界，文字留待字形生成后一起合成。 */
    public interface Canvas {
        void youzaiworldcore$pageBoundary(boolean begin, int fade, int top, int bottom);
    }

    /** 只扩展左右边界；列表上方的分页栏、下方的导航始终在裁剪区外。 */
    public void clip(GuiGraphicsExtractor g, int top, int bottom) {
        g.enableScissor(left, top, right, bottom);
    }

    /** 在已裁剪的视口中绘制新旧两页，共享同一个固定边缘。 */
    public void draw(GuiGraphicsExtractor g, Runnable pages) {
        composite(g, fade, 0, 0, pages);
    }

    /** 在已裁剪的列表内按剩余滚动距离渐隐；横向切页时左右边缘也共用这次合成。 */
    public static void drawList(GuiGraphicsExtractor g, int sides, int height, double scroll, double maxScroll,
            Runnable rows) {
        int edge = Math.clamp(height / 5, 0, 16);
        int top = (int) Math.clamp(Math.ceil(scroll), 0, edge);
        int bottom = (int) Math.clamp(Math.ceil(maxScroll - scroll), 0, edge);
        composite(g, sides, top, bottom, rows);
    }

    private static void composite(GuiGraphicsExtractor g, int sides, int top, int bottom, Runnable pages) {
        if ((sides | top | bottom) == 0 || !((Object) g instanceof Canvas canvas)) {
            pages.run();
            return;
        }
        canvas.youzaiworldcore$pageBoundary(true, sides, top, bottom);
        try {
            pages.run();
        } finally {
            canvas.youzaiworldcore$pageBoundary(false, sides, top, bottom);
        }
    }
}
