package top.csituka.youzaiworldcore.client.screen.pause;

import top.csituka.youzaiworldcore.client.render.YzuiListRow;

/** 操作区按设置列表的单列顺序排版，窄屏隐藏玩家预览。 */
public record PauseMenuLayout(Rect actions, Rect profile, Rect resume, Rect advancements, Rect statistics,
        Rect options, Rect account, Rect disconnect, Rect model, int padding, int footerY) {

    /** 不使用整体缩放，保留正常字号；最低支持 320×180 GUI 单位。 */
    public static PauseMenuLayout of(int width, int height, boolean accountAllowed) {
        boolean profileVisible = width >= 460 && height >= 260;
        int count = accountAllowed ? 6 : 5;
        int padding = height < 260 ? 8 : 12;
        int headerHeight = height < 220 ? 20 : 26;
        int fixed = padding * 2 + headerHeight + (count - 1) * YzuiListRow.GAP;
        int rowHeight = Math.clamp((height - 12 - fixed) / count, 20, YzuiListRow.MIN_HEIGHT);
        int cardHeight = fixed + count * rowHeight;
        int actionWidth = Math.min(profileVisible ? 280 : 320, width - 24);
        int profileWidth = profileVisible ? 144 : 0;
        int totalWidth = actionWidth + (profileVisible ? 12 + profileWidth : 0);
        int footerSpace = height >= cardHeight + 34 ? 22 : 0;
        int x = (width - totalWidth) / 2;
        int y = Math.max(6, (height - cardHeight - footerSpace) / 2);
        Rect actions = new Rect(x, y, actionWidth, cardHeight);
        Rect profile = new Rect(x + actionWidth + 12, y, profileWidth, cardHeight);
        int innerWidth = actionWidth - padding * 2;
        int left = x + padding, top = y + padding + headerHeight;
        int step = rowHeight + YzuiListRow.GAP;
        Rect resume = new Rect(left, top, innerWidth, rowHeight);
        Rect advancements = new Rect(left, top + step, innerWidth, rowHeight);
        Rect statistics = new Rect(left, top + 2 * step, innerWidth, rowHeight);
        Rect options = new Rect(left, top + 3 * step, innerWidth, rowHeight);
        Rect account = new Rect(left, top + 4 * step, innerWidth, accountAllowed ? rowHeight : 0);
        Rect disconnect = new Rect(left, top + (count - 1) * step, innerWidth, rowHeight);
        Rect model = new Rect(profile.x() + 12, y + 72, Math.max(0, profileWidth - 24),
                Math.max(0, profile.bottom() - 16 - (y + 72)));
        return new PauseMenuLayout(actions, profile, resume, advancements, statistics, options,
                account, disconnect, model, padding, footerSpace == 0 ? -1 : actions.bottom() + 10);
    }

    /** 控件与绘制共用同一矩形，避免视觉和点击范围不一致。 */
    public record Rect(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }
    }
}
