package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/** 精妙背包的视觉桥接。只在背包提取期间生效，不改菜单、插件尺寸或绘制层级。 */
public final class YzuiSophisticatedStyle {
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);
    private static final ClassValue<Boolean> BACKPACK_SCREEN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                String name = current.getName();
                if (name.equals("net.p3pp3rf1y.sophisticatedbackpacks.client.gui.BackpackScreen")
                        || name.equals("net.p3pp3rf1y.sophisticatedbackpacks.client.gui.BackpackSettingsScreen")) {
                    return true;
                }
            }
            return false;
        }
    };

    private YzuiSophisticatedStyle() {
    }

    public static boolean isBackpack(Screen screen) {
        return screen != null && BACKPACK_SCREEN.get(screen.getClass());
    }

    public static boolean active() {
        return ACTIVE.get();
    }

    /** 返回上一层状态；调用方必须在 finally 恢复，嵌套页面不会污染其他容器。 */
    public static boolean begin(Screen screen) {
        boolean previous = active();
        ACTIVE.set(isBackpack(screen) && YzuiTheme.enabled());
        return previous;
    }

    public static void restore(boolean previous) {
        if (previous)
            ACTIVE.set(true);
        else
            ACTIVE.remove();
    }

    /** 原版主题槽位按 18 像素间距绘制，沿用插件传入的实际坐标。 */
    public static void slots(GuiGraphicsExtractor g, int x, int y, int columns, int rows) {
        // 只接受可见 GUI 的合理规模，避免损坏的尺寸引起长循环或整数溢出。
        int maxColumns = Math.min(256, g.guiWidth() / 18 + 2);
        int maxRows = Math.min(256, g.guiHeight() / 18 + 2);
        for (int row = 0; row < Math.clamp(rows, 0, maxRows); row++) {
            for (int column = 0; column < Math.clamp(columns, 0, maxColumns); column++) {
                YzuiTheme.drawSlot(g, x + column * 18 + 1, y + row * 18 + 1, 16, 16, 3, false);
            }
        }
    }

    public static void area(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0)
            return;
        RoundedRect.fill(g, x, y, w, h, 4, YzuiTheme.surfaceLow());
        YzuiTheme.border(g, x, y, w, h, 4, YzuiTheme.outlineVariant());
    }

    /** 仅替换已核验的 Core 背景纹理，图标、流体、电量、进度和未知插件资源原样叠加。 */
    public static boolean texture(GuiGraphicsExtractor g, Identifier texture, int x, int y,
            float u, float v, int w, int h) {
        if (!active() || texture == null || w <= 0 || h <= 0
                || !texture.getNamespace().equals("sophisticatedcore"))
            return false;
        if (texture.getPath().equals("textures/gui/icons.png")) {
            return monochromeIcon(g, x, y, u, v, w, h);
        }
        if (!texture.getPath().equals("textures/gui/gui_controls.png"))
            return false;
        // UV 必须精确匹配；进度条会裁切 UV，不能按模糊范围吞掉动态内容。
        if (u == 71 && v == 216 && w == 26 && h == 26) {
            YzuiTheme.drawSlot(g, x + 5, y + 5, 16, 16, 3, false, YzuiTheme.SlotStyle.RESULT);
            YzuiTheme.border(g, x, y, w, h, 4, YzuiTheme.primary());
        } else if (u == 29 && v == 202 && w == 68 && h == 54) {
            area(g, x, y, w, h);
            YzuiTheme.drawSlot(g, x + 1, y + 1, 16, 16, 3, false);
            YzuiTheme.drawSlot(g, x + 1, y + 37, 16, 16, 3, false);
            YzuiTheme.drawSlot(g, x + 47, y + 19, 16, 16, 3, false, YzuiTheme.SlotStyle.RESULT);
            g.fill(x + 20, y + 25, x + 39, y + 27, YzuiTheme.textMuted());
            for (int row = -4; row <= 4; row++) {
                int end = x + 42 - Math.abs(row);
                g.fill(end - 2, y + 26 + row, end, y + 27 + row, YzuiTheme.textMuted());
            }
        } else if (u == 29 && v == 146 && w == 81 && h == 56) {
            area(g, x, y, w, h);
        } else if (u == 110 && w == 16 && h == 18 && (v == 148 || v == 166 || v == 184)) {
            YzuiTheme.drawSlot(g, x + 1, y + 1, w - 2, h - 2, 3, v == 184,
                    v == 166 ? YzuiTheme.SlotStyle.ACCENT : YzuiTheme.SlotStyle.NORMAL);
        } else if ((u == 29 || u == 41) && v == 131 && w == 12 && h == 15) {
            RoundedRect.fill(g, x + 3, y + 1, w - 6, h - 2, 3,
                    u == 41 ? YzuiTheme.outlineVariant() : YzuiTheme.primary());
        } else if (u == 29 && w == 18 && h == 18 && (v == 30 || v == 48 || v == 66)) {
            // 储罐/电池分段底板连续衔接，保留其后绘制的真实内容与刻度。
            g.fill(x, y, x + w, y + h, YzuiTheme.surfaceLow());
            g.fill(x, y, x + 1, y + h, YzuiTheme.outlineVariant());
            g.fill(x + w - 1, y, x + w, y + h, YzuiTheme.outlineVariant());
            if (v == 30)
                g.fill(x, y, x + w, y + 1, YzuiTheme.outlineVariant());
            if (v == 66)
                g.fill(x, y + h - 1, x + w, y + h, YzuiTheme.outlineVariant());
        } else {
            return false;
        }
        return true;
    }

    /** 原排序字母和翻页图标为近黑色，在深色底板上改为主题字形/几何线。 */
    private static boolean monochromeIcon(GuiGraphicsExtractor g, int x, int y, float u, float v, int w, int h) {
        String label = null;
        if (w == 12 && h == 12) {
            if (u == 24 && v == 144)
                label = "N";
            else if (u == 12 && v == 144)
                label = "T";
            else if (u == 36 && v == 144)
                label = "#";
            else if (u == 0 && v == 156)
                label = "M";
        }
        if (label != null) {
            var font = Minecraft.getInstance().font;
            g.text(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2 + 1,
                    YzuiTheme.text(), false);
            return true;
        }
        if (v == 144 && h == 12 && w == 8 && (u == 48 || u == 56)) {
            int direction = u == 48 ? -1 : 1;
            int center = x + w / 2;
            for (int row = -3; row <= 3; row++) {
                int offset = center + direction * (3 - Math.abs(row));
                g.fill(offset, y + h / 2 + row, offset + 2, y + h / 2 + row + 1, YzuiTheme.text());
            }
            return true;
        }
        return false;
    }
}
