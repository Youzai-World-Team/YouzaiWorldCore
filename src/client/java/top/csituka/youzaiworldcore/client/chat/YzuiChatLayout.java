package top.csituka.youzaiworldcore.client.chat;

/**
 * 浮动聊天 HUD 的 GUI 像素布局。绘制、输入框与补全命中区域共用坐标。
 * 位置、独立宽高与 HUD 缩放共同决定实际区域，并约束在当前窗口内。
 */
public record YzuiChatLayout(int x, int y, int width, int height, int screenWidth, int screenHeight, boolean focused) {
    public static final int INSET = 10;
    public static final int HEADER = 48;
    public static final int FOOTER = 44;

    /** 创建底部对齐的默认面板，供独立布局调用使用。 */
    public static YzuiChatLayout of(int screenWidth, int screenHeight, int configuredWidth) {
        return of(screenWidth, screenHeight, configuredWidth, 180);
    }

    /** 最小高度保证输入可达，实际 HUD 由 at 按持久化位置创建。 */
    public static YzuiChatLayout of(int screenWidth, int screenHeight, int configuredWidth, int configuredHeight) {
        return at(screenWidth, screenHeight, 8, screenHeight - Math.max(120, configuredHeight) - 8,
                Math.max(160, configuredWidth), Math.max(120, configuredHeight), true);
    }

    /** 按 HUD 编辑位置创建屏幕内的浮动区域；窗口缩小时保留输入与分组操作。 */
    public static YzuiChatLayout at(int sw, int sh, int left, int top, int requestedWidth, int requestedHeight, boolean focused) {
        int margin = Math.min(8, Math.max(0, Math.min(sw, sh) / 12));
        int w = Math.max(24, Math.min(requestedWidth, sw - margin * 2));
        int h = Math.max(24, Math.min(requestedHeight, sh - margin * 2));
        return new YzuiChatLayout(Math.clamp(left, margin, Math.max(margin, sw - w - margin)),
                Math.clamp(top, margin, Math.max(margin, sh - h - margin)), w, h, sw, sh, focused);
    }

    public boolean compact() { return height < 150; }
    public int headerHeight() { return compact() ? 24 : HEADER; }
    public int footerHeight() { return compact() ? 28 : FOOTER; }
    public int tabsY() { return y + (compact() ? 4 : 26); }

    public int textX() { return x + INSET; }
    public int textWidth() { return Math.max(4, width - INSET * 2); }
    public int fieldY() { return y + height - footerHeight() + 4; }
    public int messageBottom() { return focused ? fieldY() - 14 : y + height - 6; }
    public int messageHeight() { return Math.max(0, messageBottom() - y - headerHeight() - 4); }

    /** 给小窗口预留完整的说明区，再确定原版补全可见行数。 */
    public int suggestionLimit() {
        return Math.max(1, Math.min(10, (height - headerHeight() - footerHeight() - 34) / 12));
    }

    /** 宽窗口将补全停靠右侧，窄窗口叠在消息区内；输入框始终可见。 */
    public Dock dock(int listHeight) {
        if (focused && x > 0 && y == 0 && height == screenHeight) {
            int description = Math.min(58, Math.max(0, fieldY() - headerHeight() - listHeight - 12));
            return new Dock(textX(), Math.max(y + headerHeight(), fieldY() - listHeight - description - 12),
                    Math.min(300, textWidth()), listHeight, description);
        }
        int right = x + width + 8;
        boolean beside = screenWidth - right - 8 >= 150;
        boolean left = !beside && x - 16 >= 150;
        int dockWidth = beside ? Math.min(260, screenWidth - right - 8) : left ? Math.min(260, x - 16) : textWidth();
        int dockX = beside ? right : left ? x - dockWidth - 8 : textX();
        int top = beside || left ? y + headerHeight() : Math.max(y + headerHeight(), fieldY() - listHeight - 66);
        int descriptionHeight = Math.max(0, Math.min(58, fieldY() - top - listHeight - 8));
        return new Dock(dockX, top, dockWidth, listHeight, descriptionHeight);
    }

    /** 原版 Rect2i 使用此区域；说明区不接收补全点击。 */
    public record Dock(int x, int y, int width, int listHeight, int descriptionHeight) {
        public int descriptionY() { return y + listHeight + 6; }
    }
}
