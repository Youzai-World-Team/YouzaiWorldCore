package top.csituka.youzaiworldcore.client.tpa;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiLineIcon;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.network.TpaResponsePayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 传送请求确认条：图标从上飞入，随后向右侧展开内容，整组始终水平居中。
 * <p>
 * 按 Y 同意、按 N 拒绝；60 秒内未处理自动收起，与服务端的请求有效期一致。
 * </p>
 */
@SuppressWarnings("null")
public final class TpaToast {

    private static final long FLY_MS = 240L;
    private static final long EXPAND_DELAY_MS = FLY_MS + 100L;
    private static final long EXPAND_MS = 200L;
    private static final long HIDE_MS = 160L;
    private static final long TTL_MS = 60_000L;

    private static final int ICON = 22;
    private static final int GLYPH = 16;
    private static final int GAP = 6;
    private static final int PANEL_H = 34;
    private static final int TOP = 10;
    private static final int MIN_PANEL_W = 150;
    private static final int MAX_PANEL_W = 250;

    private static String requester = "";
    private static Component title = Component.empty();
    private static Component hint = Component.empty();
    private static long shownAt;
    private static long dismissedAt = -1L;

    private TpaToast() {
    }

    /** 收到新的传送请求：覆盖上一条并重新播放入场动画。 */
    public static void show(String name) {
        requester = name == null ? "" : name;
        title = Component.translatable("screen.youzaiworldcore.tpa.request", requester);
        hint = Component.translatable("screen.youzaiworldcore.tpa.hint");
        shownAt = System.currentTimeMillis();
        dismissedAt = -1L;
        DebugLogger.CLIENT.debug("TpaToast", "显示传送请求确认条: {}", requester);
    }

    /** 切换界面或断线时收起，避免残留。 */
    public static void clear() {
        requester = "";
        dismissedAt = -1L;
    }

    /**
     * 处理 Y / N：容器界面里也能应答，其他界面（聊天、告示牌、书与笔等输入界面）一律放行，
     * 避免把玩家的输入吞掉。
     *
     * @return 本次按键是否已被确认条消费
     */
    public static boolean handleKey(int key) {
        if (requester.isEmpty() || dismissedAt >= 0) return false;
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen != null && (!(screen instanceof AbstractContainerScreen<?>)
                || screen.getFocused() instanceof EditBox))
            return false;
        boolean accept;
        if (key == InputConstants.KEY_Y) accept = true;
        else if (key == InputConstants.KEY_N) accept = false;
        else return false;
        dismissedAt = System.currentTimeMillis();
        ClientPlayNetworking.send(new TpaResponsePayload(accept));
        DebugLogger.CLIENT.debug("TpaToast", "传送请求 {}: {}", accept ? "同意" : "拒绝", requester);
        return true;
    }

    public static void render(GuiGraphicsExtractor g) {
        if (requester.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (dismissedAt < 0 && now - shownAt > TTL_MS) {
            clear();
            return;
        }
        float hide = dismissedAt < 0 ? 0f : Math.clamp((now - dismissedAt) / (float) HIDE_MS, 0f, 1f);
        if (hide >= 1f) {
            clear();
            return;
        }

        Font font = Minecraft.getInstance().font;
        int fullWidth = Math.clamp(Math.max(font.width(title), font.width(hint)) + 20,
                MIN_PANEL_W, MAX_PANEL_W);
        float fly = ease(Math.clamp((now - shownAt) / (float) FLY_MS, 0f, 1f));
        float expand = ease(Math.clamp((now - shownAt - EXPAND_DELAY_MS) / (float) EXPAND_MS, 0f, 1f));
        float alpha = 1f - hide;
        int panelWidth = Math.round(fullWidth * expand);
        int total = ICON + (panelWidth > 0 ? GAP + panelWidth : 0);
        int left = (g.guiWidth() - total) / 2;
        int iconY = Math.round(Mth.lerp(fly, -ICON - 8f, TOP + (PANEL_H - ICON) / 2f) - hide * 10f);

        icon(g, left, iconY, alpha);
        if (panelWidth > 0)
            panel(g, font, left + ICON + GAP, TOP, panelWidth, fullWidth, alpha * Math.min(1f, expand * 2f),
                    Math.clamp(1f - (now - shownAt) / (float) TTL_MS, 0f, 1f));
    }

    /** 双向箭头：一端表示请求者，一端表示被请求者，与地图按钮同一套线条描边。 */
    private static void icon(GuiGraphicsExtractor g, int x, int y, float alpha) {
        RoundedRect.fill(g, x, y, ICON, ICON, 7, YzuiTheme.alpha(YzuiTheme.primary(), alpha));
        int color = YzuiTheme.alpha(YzuiTheme.onPrimary(), alpha);
        g.pose().pushMatrix();
        g.pose().translate(x + (ICON - GLYPH) / 2f, y + (ICON - GLYPH) / 2f);
        try {
            YzuiLineIcon.line(g, 3, 4, 11, 4, color);
            YzuiLineIcon.line(g, 11, 4, 8, 1, color);
            YzuiLineIcon.line(g, 11, 4, 8, 7, color);
            YzuiLineIcon.line(g, 5, 12, 13, 12, color);
            YzuiLineIcon.line(g, 5, 12, 8, 9, color);
            YzuiLineIcon.line(g, 5, 12, 8, 15, color);
        } finally {
            g.pose().popMatrix();
        }
    }

    private static void panel(GuiGraphicsExtractor g, Font font, int x, int y, int width, int fullWidth,
            float alpha, float remaining) {
        RoundedRect.fill(g, x, y, width, PANEL_H, 10, YzuiTheme.multiplyAlpha(YzuiTheme.surface(), alpha));
        g.enableScissor(x, y, x + width, y + PANEL_H);
        try {
            g.text(font, font.plainSubstrByWidth(title.getString(), fullWidth - 20), x + 10, y + 7,
                    YzuiTheme.alpha(YzuiTheme.text(), alpha), false);
            g.text(font, font.plainSubstrByWidth(hint.getString(), fullWidth - 20), x + 10, y + 19,
                    YzuiTheme.alpha(YzuiTheme.primary(), alpha), false);
            // 剩余时间条：左端固定，右端随时间向左收缩。
            int track = Math.max(0, width - 20);
            RoundedRect.fill(g, x + 10, y + PANEL_H - 4, Math.round(track * remaining), 2, 1,
                    YzuiTheme.alpha(YzuiTheme.primary(), alpha * 0.7f));
        } finally {
            g.disableScissor();
        }
    }

    private static float ease(float t) {
        float inverse = 1f - t;
        return 1f - inverse * inverse * inverse;
    }
}
