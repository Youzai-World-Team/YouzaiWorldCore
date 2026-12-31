package top.csituka.youzaiworldcore.client.chat;

/**
 * 全屏聊天与浮动 HUD 的 GUI 像素布局。绘制、输入框与补全命中区域共用坐标。
 * 位置、独立宽高与 HUD 缩放共同决定实际区域，并约束在当前窗口内。
 */
public record YzuiChatLayout(int x, int y, int width, int height, int screenWidth, int screenHeight, boolean focused) {
    public static final int INSET = 12;
    public static final int HEADER = 48;
    public static final int FOOTER = 44;
    /** 补全行含 1 个单位的间隙，文字上下各留 3 个单位。 */
    public static final int SUGGESTION_STEP = 16;

    /** 全屏会话在左栏之外的剩余空间中展开。 */
    public static YzuiChatLayout fullscreen(int sw, int sh) {
        int sidebar = Math.clamp(sw / 4, Math.min(80, sw / 3), Math.min(180, sw / 3));
        return new YzuiChatLayout(sidebar, 0, sw - sidebar, sh, sw, sh, true);
    }

    /** 矮窗口优先保证四个频道和玩家搜索可见。 */
    public int channelTop() { return compact() ? 33 : 38; }
    public int channelStep() { return Math.clamp((height - 72) / 6, 16, 37); }
    public int contactsTop() { return channelTop() + channelStep() * 4 + 20; }
    public int contactRows() { return Math.max(0, (height - contactsTop() - 5) / 26); }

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
    public int headerHeight() { return compact() && !fullscreen() ? 24 : HEADER; }
    public int footerHeight() { return compact() ? 28 : FOOTER; }
    public int tabsY() { return y + (compact() ? 4 : 26); }

    public int textX() { return x + INSET; }
    public int textWidth() { return Math.max(4, width - INSET * 2); }
    public int fieldY() { return y + height - footerHeight() + 4; }
    public int messageBottom() { return focused ? fieldY() - 14 : y + height - 8; }
    public int messageHeight() { return Math.max(0, messageBottom() - y - headerHeight() - 4); }

    /** 候选列表最多占聊天区高度的三分之一，矮窗口优先保留用途说明。 */
    public int suggestionLimit() {
        int available = height - headerHeight() - footerHeight() - 34;
        return Math.clamp(Math.min(available, height / 3) / SUGGESTION_STEP, 1, 10);
    }

    private boolean fullscreen() { return focused && x > 0 && y == 0 && height == screenHeight; }

    /** 全屏补全锚定输入框上方，浮动 HUD 在空间足够时将补全停靠侧面。 */
    public Dock dock(int listHeight) {
        if (fullscreen()) {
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
