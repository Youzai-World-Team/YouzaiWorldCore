package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;

/** 对应 picpony-front 的 Slider。设置页以两个设计单位对应一个 GUI 单位，紧凑控件按剩余高度缩放。 */
public final class YzuiSlider {
    public static final int HEADER_HEIGHT = 14;
    public static final int TRACK_AREA_HEIGHT = 24;
    private static final int HANDLE_INSET = 4;
    public static final int SIDE_PADDING = 11 - HANDLE_INSET;
    private final YzuiHover press = new YzuiHover();

    /** 只读取原版当前值和消息，点击、拖动、旁白及延迟保存均由原控件处理。 */
    public void draw(GuiGraphicsExtractor g, AbstractSliderButton slider, double value, boolean dragging,
            boolean settings) {
        int x = slider.getX(), y = slider.getY(), w = slider.getWidth(), h = slider.getHeight();
        float opacity = slider.getAlpha() * (slider.active ? 1f : YzuiControls.DISABLED_OPACITY);
        if (opacity <= 0 || w <= 0 || h <= 0)
            return;
        // 设置行把标题放在点击区域上方；紧凑预览空间不足时优先保留轨道。
        int lineHeight = Minecraft.getInstance().font.lineHeight + 1;
        int caption = !settings && h >= lineHeight + 6 ? lineHeight : 0;
        if (settings || caption > 0) {
            int padding = settings ? SIDE_PADDING : 0;
            header(g, slider.getMessage(), x - padding, settings ? y - HEADER_HEIGHT : y,
                    w + 2 * padding, YzuiTheme.alpha(YzuiTheme.text(), opacity));
        }
        if (w <= 2 * HANDLE_INSET)
            return;

        boolean focus = slider.active && YzuiControls.keyboardFocus(slider.isFocused());
        drawTrack(g, x + HANDLE_INSET, x + w - HANDLE_INSET, y + (h + caption) * 0.5f,
                h - caption, value, settings, focus, slider.active && dragging, opacity);
    }

    /** 竖向设置滑块：最小值在底部，轨道端点同时是手柄中心的移动边界。 */
    public void drawVertical(GuiGraphicsExtractor g, float centerX, int top, int bottom, double value, boolean dragging) {
        if (bottom <= top) return;
        g.pose().pushMatrix();
        try {
            g.pose().translate(centerX, bottom);
            g.pose().rotate((float) (-Math.PI / 2));
            drawTrack(g, 0, bottom - top, 0, TRACK_AREA_HEIGHT, value, true, false, dragging, 1f);
        } finally {
            g.pose().popMatrix();
        }
    }

    private void drawTrack(GuiGraphicsExtractor g, float left, float right, float cy, int height,
            double value, boolean settings, boolean focus, boolean dragging, float opacity) {
        float pressed = press.sample(focus || dragging);
        float cx = left + (float) Math.clamp(value, 0d, 1d) * (right - left);
        float scale = Math.min(1f, height / (settings ? TRACK_AREA_HEIGHT : 14f));
        float halfHeight = (settings ? 11 : 7) * scale;
        float radius = (settings ? 4 : 3) * scale;
        float gap = settings ? 4 : 3;
        int primary = YzuiTheme.alpha(YzuiTheme.primary(), opacity);
        if (cx - gap > left)
            RoundedRect.track(g, left, cx - gap, cy, radius * 2, radius, 1, primary);
        if (cx + gap < right) {
            RoundedRect.track(g, cx + gap, right, cy, radius * 2, 1, radius,
                    YzuiTheme.alpha(YzuiTheme.secondaryContainer(), opacity));
            // 圆点随未选段一起消失，不能穿过手柄旁的留白。
            if (cx + gap <= right - radius - scale)
                RoundedRect.pill(g, right - radius - scale, cy - scale, 2 * scale, 2 * scale, primary);
        }
        if (focus)
            RoundedRect.panel(g, cx - 3, cy - halfHeight - 1, 6, 2 * halfHeight + 2, 3, 3, 1, primary);
        float ink = 2 - pressed;
        RoundedRect.pill(g, cx - ink * 0.5f, cy - halfHeight, ink, halfHeight * 2, primary);
    }

    private static void header(GuiGraphicsExtractor g, Component message, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        Component name = message;
        Component value = null;
        if (message.getContents() instanceof TranslatableContents text && message.getSiblings().isEmpty()
                && text.getArgs().length == 2 && text.getArgs()[0] instanceof Component label
                && text.getArgs()[1] instanceof Component current
                && (text.getKey().equals("options.generic_value") || text.getKey().equals("map.youzaiworldcore.setting_value"))) {
            name = label;
            value = current;
        } else {
            // 百分比、像素等单位属于翻译模板，保留本地化后的完整数值。
            String line = message.getString();
            int split = line.indexOf('：');
            if (split < 0)
                split = line.indexOf(": ");
            if (split > 0 && split < line.length() - 1) {
                name = Component.literal(line.substring(0, split).strip());
                value = Component.literal(line.substring(split + 1).strip());
            }
        }
        if (value != null) {
            int valueWidth = Math.min(font.width(value), width * 2 / 3);
            YzuiTheme.label(g, font, value, x + width - valueWidth, y, valueWidth, color, false);
            width -= valueWidth + 8;
        }
        YzuiTheme.label(g, font, name, x, y, width, color, false);
    }
}
