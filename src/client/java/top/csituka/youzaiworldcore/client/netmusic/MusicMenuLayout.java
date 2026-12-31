package top.csituka.youzaiworldcore.client.netmusic;

import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.screen.element.MenuLayout;

/** 音乐工作区共用菜单的标题栏和页脚，正文根据导航方向选择翻页视口。 */
record MusicMenuLayout(int x, int y, int width, int height, int navigationWidth, boolean horizontal) {
    static final int ACTION_STEP = 23;
    static final int TRACK_HEADER_HEIGHT = 14;
    private static final int TAB_HEIGHT = 26;
    private static final int TAB_MARGIN = 8;
    private static final int HEADER_BOTTOM = 10 + MenuLayout.NAVIGATION_SIZE;

    /** 导航入口的点击范围和分组轮廓。 */
    record NavigationItem(int x, int y, int width, int height, YzuiListRow shape) {}

    /** 菜单最小逻辑高度为 360，沿用缩放前的 GUI 高度判断是否需要顶栏。 */
    static MusicMenuLayout fit(int screenWidth, int screenHeight, float scale) {
        var menu = new MenuLayout(screenWidth, screenHeight);
        int x = menu.shellLeft();
        int width = screenWidth - 2 * x;
        boolean horizontal = Math.round(screenHeight * scale) < 342;
        int navigation = horizontal ? 0 : width < 560 ? 42 : 128;
        return new MusicMenuLayout(x, 0, width, menu.contentBottom(), navigation, horizontal);
    }

    /** 歌词占满当前窗口，播放栏贴近屏幕底边，不再为导航或分页留空间。 */
    static MusicMenuLayout lyrics(int screenWidth, int screenHeight) {
        return new MusicMenuLayout(0, 0, screenWidth, screenHeight, 0, false);
    }

    int contentX() { return x + navigationWidth + 12; }
    int contentWidth() { return width - navigationWidth - 24; }
    int bodyY() { return horizontal ? HEADER_BOTTOM + 2 * TAB_MARGIN + TAB_HEIGHT : MenuLayout.CONTENT_TOP; }
    int playerHeight() { return height < 280 ? 50 : 58; }
    int coverSize() { return playerHeight() < 58 ? 26 : 30; }
    int playerY() { return y + height - playerHeight(); }
    int footerY() { return playerY() - 33; }
    int pageTop() { return horizontal ? bodyY() : HEADER_BOTTOM + TAB_MARGIN; }
    int pageBottom() { return playerY() - 12; }
    YzuiPageWindow pageWindow() {
        return horizontal ? YzuiPageWindow.around(contentX(), contentWidth(), 2 * x + width)
                : YzuiPageWindow.vertical(contentX() - 2, contentX() + contentWidth() + 2, pageBottom() - pageTop());
    }
    int rowStep() { return height < 280 ? 25 : 31; }
    boolean rail() { return navigationWidth > 0 && navigationWidth < 80; }

    /** 常规行高沿用设置列表，空间不足时等比压紧各行，给底部播放栏留出间距。 */
    NavigationItem navigationItem(int index, int count) {
        int gap = YzuiListRow.GAP;
        boolean first = index == 0, last = index == count - 1;
        if (horizontal) {
            int extent = contentWidth() + gap;
            int start = index * extent / count;
            int end = (index + 1) * extent / count - gap;
            return new NavigationItem(contentX() + start, HEADER_BOTTOM + TAB_MARGIN,
                    end - start, TAB_HEIGHT, YzuiListRow.horizontal(first, last));
        }
        int top = bodyY();
        int available = pageBottom() - top - (count - 1) * gap;
        int rowHeight = Math.min(YzuiListRow.MIN_HEIGHT, available / count);
        return new NavigationItem(x + 12, top + index * (rowHeight + gap), navigationWidth - 12, rowHeight,
                YzuiListRow.vertical(first, last));
    }
}
