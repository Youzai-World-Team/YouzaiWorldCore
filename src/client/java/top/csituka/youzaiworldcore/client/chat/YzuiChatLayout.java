package top.csituka.youzaiworldcore.client.chat;

/**
 * 聊天侧栏的 GUI 像素布局。绘制、输入框与补全命中区域共用同一组坐标。
 * 聊天宽度沿用原版配置，展开高度随窗口适配；不引入额外配置文件。
 */
public record YzuiChatLayout(int x, int y, int width, int height, int screenWidth, int screenHeight) {
    public static final int INSET = 10;
    public static final int HEADER = 26;
    public static final int FOOTER = 44;

    /** 在当前 GUI 尺寸内创建左侧、底部对齐的高面板。 */
    public static YzuiChatLayout of(int screenWidth, int screenHeight, int configuredWidth) {
        return of(screenWidth, screenHeight, configuredWidth, 180);
    }

    /** 展开高度沿用原版「聊天聚焦高度」，最小高度保证输入和说明可达。 */
    public static YzuiChatLayout of(int screenWidth, int screenHeight, int configuredWidth, int configuredHeight) {
        int margin = Math.min(8, Math.max(0, Math.min(screenWidth, screenHeight) / 12));
        int availableWidth = Math.max(24, screenWidth - margin * 2);
        int width = Math.min(availableWidth, Math.min(configuredWidth + INSET * 2,
                Math.max(140, (int) (screenWidth * 0.46))));
        int maximumHeight = Math.min(screenHeight - margin * 2, Math.max(120, (int) (screenHeight * 0.84)));
        int minimumHeight = Math.min(maximumHeight, 120);
        float fraction = Math.clamp((configuredHeight - 20) / 160f, 0f, 1f);
        int height = minimumHeight + Math.round((maximumHeight - minimumHeight) * fraction);
        return new YzuiChatLayout(margin, screenHeight - margin - height, width, height,
                screenWidth, screenHeight);
    }

    public int textX() { return x + INSET; }
    public int textWidth() { return Math.max(4, width - INSET * 2); }
    public int fieldY() { return y + height - FOOTER + 4; }
    public int messageBottom() { return fieldY() - 14; }
    public int messageHeight() { return Math.max(9, messageBottom() - y - HEADER - 20); }

    /** 给小窗口预留完整的说明区，再确定原版补全可见行数。 */
    public int suggestionLimit() {
        return Math.max(1, Math.min(10, (height - HEADER - FOOTER - 66) / 12));
    }

    /** 宽窗口将补全停靠右侧，窄窗口叠在消息区内；输入框始终可见。 */
    public Dock dock(int listHeight) {
        int right = x + width + 8;
        boolean beside = screenWidth - right - 8 >= 150;
        int dockWidth = beside ? Math.min(260, screenWidth - right - 8) : textWidth();
        int dockX = beside ? right : textX();
        int top = beside ? y + HEADER : Math.max(y + HEADER, fieldY() - listHeight - 66);
        int descriptionHeight = Math.max(0, Math.min(58, fieldY() - top - listHeight - 8));
        return new Dock(dockX, top, dockWidth, listHeight, descriptionHeight);
    }

    /** 原版 Rect2i 使用此区域；说明区不接收补全点击。 */
    public record Dock(int x, int y, int width, int listHeight, int descriptionHeight) {
        public int descriptionY() { return y + listHeight + 6; }
    }
}
