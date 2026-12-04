package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 菜单的 16×16 线性图标；几何绘制跟随主题，不依赖字体符号或图片内文字。 */
public enum MenuIcon {
    WORLD, MAIL, LEVEL, ACCOUNT, CROWN, SETTINGS, WEBSITE, BOOK, EVENTS, SURVEY, REPORT, ADMIN,
    HOME, GAME, BUILD, COMMAND, PORTAL, CLOSE, BACK, MAP, EXIT, CHEVRON_LEFT, CHEVRON_RIGHT, COPY, SHARE,
    EDIT, TRASH, CHECK, PLUS, PIN, ROUTE, TARGET, NAVIGATE, STOP, EYE, EYE_OFF, ARROW_UP, ARROW_DOWN, CHEVRON_DOWN;

    /** 在按钮区域内居中绘制线条图标，保留窄小翻页按钮的边距。 */
    public void renderCentered(GuiGraphicsExtractor g, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) return;
        int size = Math.max(1, Math.min(16, Math.min(width, height) - 2));
        render(g, x + (width - size) / 2, y + (height - size) / 2, size, color);
    }

    /** 固定正方形图标框，横纵使用相同比例缩放，保留调用方的页面变换。 */
    public void render(GuiGraphicsExtractor g, int x, int y, int size, int color) {
        if (size <= 0) return;
        g.pose().pushMatrix();
        try {
            g.pose().translate(x, y);
            float scale = size / 16f;
            g.pose().scale(scale, scale);
            render(g, 0, 0, color);
        } finally {
            g.pose().popMatrix();
        }
    }

    /** 在逻辑 GUI 坐标中绘制图标，颜色已包含调用方的透明度。 */
    public void render(GuiGraphicsExtractor g, int x, int y, int color) {
        switch (this) {
            case COPY -> {
                box(g, x, y, 5, 5, 8, 9, color);
                line(g, x, y, 2, 10, 2, 2, color);
                line(g, x, y, 2, 2, 10, 2, color);
                line(g, x, y, 10, 2, 10, 3, color);
                line(g, x, y, 2, 10, 3, 10, color);
            }
            case SHARE -> {
                box(g, x, y, 1, 5, 4, 4, color);
                box(g, x, y, 11, 1, 4, 4, color);
                box(g, x, y, 11, 11, 4, 4, color);
                line(g, x, y, 6, 6, 11, 4, color);
                line(g, x, y, 6, 10, 11, 12, color);
            }
            case EDIT -> {
                line(g, x, y, 3, 13, 11, 5, color);
                line(g, x, y, 5, 15, 13, 7, color);
                line(g, x, y, 3, 13, 5, 15, color);
                line(g, x, y, 11, 5, 13, 7, color);
                line(g, x, y, 1, 15, 3, 13, color);
                line(g, x, y, 12, 4, 14, 6, color);
            }
            case TRASH -> {
                line(g, x, y, 2, 4, 14, 4, color);
                line(g, x, y, 6, 2, 10, 2, color);
                line(g, x, y, 6, 2, 6, 4, color);
                line(g, x, y, 10, 2, 10, 4, color);
                line(g, x, y, 4, 5, 4, 14, color);
                line(g, x, y, 12, 5, 12, 14, color);
                line(g, x, y, 4, 14, 12, 14, color);
                line(g, x, y, 7, 7, 7, 12, color);
                line(g, x, y, 9, 7, 9, 12, color);
            }
            case CHECK -> {
                line(g, x, y, 2, 8, 6, 12, color);
                line(g, x, y, 6, 12, 14, 4, color);
                line(g, x, y, 3, 8, 6, 11, color);
                line(g, x, y, 6, 11, 13, 4, color);
            }
            case PLUS -> {
                line(g, x, y, 7, 2, 7, 13, color);
                line(g, x, y, 8, 2, 8, 13, color);
                line(g, x, y, 2, 7, 13, 7, color);
                line(g, x, y, 2, 8, 13, 8, color);
            }
            case PIN -> {
                box(g, x, y, 5, 2, 6, 6, color);
                line(g, x, y, 5, 8, 8, 14, color);
                line(g, x, y, 11, 8, 8, 14, color);
                box(g, x, y, 7, 4, 2, 2, color);
            }
            case ROUTE -> {
                box(g, x, y, 2, 2, 2, 2, color);
                line(g, x, y, 5, 5, 6, 6, color);
                box(g, x, y, 7, 7, 2, 2, color);
                line(g, x, y, 10, 10, 11, 11, color);
                box(g, x, y, 12, 12, 2, 2, color);
            }
            case TARGET -> {
                box(g, x, y, 3, 3, 10, 10, color);
                box(g, x, y, 6, 6, 4, 4, color);
                line(g, x, y, 8, 0, 8, 2, color);
                line(g, x, y, 8, 13, 8, 15, color);
                line(g, x, y, 0, 8, 2, 8, color);
                line(g, x, y, 13, 8, 15, 8, color);
            }
            case NAVIGATE -> {
                line(g, x, y, 1, 7, 14, 1, color);
                line(g, x, y, 14, 1, 9, 15, color);
                line(g, x, y, 9, 15, 7, 9, color);
                line(g, x, y, 7, 9, 1, 7, color);
                line(g, x, y, 7, 9, 14, 1, color);
            }
            case STOP -> g.fill(x + 4, y + 4, x + 12, y + 12, color);
            case EYE -> {
                line(g, x, y, 1, 8, 4, 4, color);
                line(g, x, y, 4, 4, 12, 4, color);
                line(g, x, y, 12, 4, 15, 8, color);
                line(g, x, y, 15, 8, 12, 12, color);
                line(g, x, y, 12, 12, 4, 12, color);
                line(g, x, y, 4, 12, 1, 8, color);
                box(g, x, y, 6, 6, 4, 4, color);
            }
            case EYE_OFF -> {
                line(g, x, y, 1, 8, 4, 4, color);
                line(g, x, y, 4, 4, 12, 4, color);
                line(g, x, y, 12, 4, 15, 8, color);
                line(g, x, y, 15, 8, 12, 12, color);
                line(g, x, y, 12, 12, 4, 12, color);
                line(g, x, y, 4, 12, 1, 8, color);
                line(g, x, y, 2, 2, 14, 14, color);
                line(g, x, y, 3, 2, 14, 13, color);
            }
            case ARROW_UP -> {
                line(g, x, y, 8, 2, 3, 7, color);
                line(g, x, y, 8, 2, 13, 7, color);
                line(g, x, y, 7, 3, 7, 13, color);
                line(g, x, y, 8, 2, 8, 13, color);
            }
            case ARROW_DOWN -> {
                line(g, x, y, 8, 13, 3, 8, color);
                line(g, x, y, 8, 13, 13, 8, color);
                line(g, x, y, 7, 2, 7, 12, color);
                line(g, x, y, 8, 2, 8, 13, color);
            }
            case CHEVRON_LEFT -> {
                line(g, x, y, 10, 3, 5, 8, color);
                line(g, x, y, 5, 8, 10, 13, color);
            }
            case CHEVRON_DOWN -> {
                line(g, x, y, 4, 6, 8, 10, color);
                line(g, x, y, 8, 10, 12, 6, color);
            }
            case CHEVRON_RIGHT -> {
                line(g, x, y, 6, 3, 11, 8, color);
                line(g, x, y, 11, 8, 6, 13, color);
            }
            case EXIT -> {
                line(g, x, y, 8, 2, 2, 2, color);
                line(g, x, y, 2, 2, 2, 14, color);
                line(g, x, y, 2, 14, 8, 14, color);
                line(g, x, y, 8, 2, 8, 5, color);
                line(g, x, y, 8, 11, 8, 14, color);
                line(g, x, y, 6, 8, 14, 8, color);
                line(g, x, y, 11, 5, 14, 8, color);
                line(g, x, y, 14, 8, 11, 11, color);
            }
            case MAP -> {
                line(g, x, y, 1, 3, 5, 1, color);
                line(g, x, y, 5, 1, 11, 4, color);
                line(g, x, y, 11, 4, 15, 2, color);
                line(g, x, y, 1, 3, 1, 14, color);
                line(g, x, y, 5, 1, 5, 12, color);
                line(g, x, y, 11, 4, 11, 15, color);
                line(g, x, y, 15, 2, 15, 13, color);
                line(g, x, y, 1, 14, 5, 12, color);
                line(g, x, y, 5, 12, 11, 15, color);
                line(g, x, y, 11, 15, 15, 13, color);
            }
            case CLOSE -> {
                line(g, x, y, 4, 4, 12, 12, color);
                line(g, x, y, 12, 4, 4, 12, color);
            }
            case BACK -> {
                line(g, x, y, 9, 3, 4, 8, color);
                line(g, x, y, 4, 8, 9, 13, color);
                line(g, x, y, 4, 8, 13, 8, color);
            }
            case MAIL -> {
                box(g, x, y, 2, 4, 12, 9, color);
                line(g, x, y, 2, 4, 8, 9, color);
                line(g, x, y, 8, 9, 14, 4, color);
            }
            case ACCOUNT -> {
                box(g, x, y, 6, 2, 4, 4, color);
                line(g, x, y, 3, 13, 3, 10, color);
                line(g, x, y, 3, 10, 6, 8, color);
                line(g, x, y, 6, 8, 10, 8, color);
                line(g, x, y, 10, 8, 13, 10, color);
                line(g, x, y, 13, 10, 13, 13, color);
                line(g, x, y, 3, 13, 13, 13, color);
            }
            case WORLD, WEBSITE -> {
                YzuiTheme.border(g, x + 1, y + 1, 15, 15, 7, color);
                YzuiTheme.border(g, x + 5, y + 1, 7, 15, 3, color);
                line(g, x, y, 2, 8, 14, 8, color);
            }
            case LEVEL -> {
                line(g, x, y, 2, 13, 2, 9, color);
                line(g, x, y, 6, 13, 6, 6, color);
                line(g, x, y, 10, 13, 10, 3, color);
                line(g, x, y, 14, 13, 14, 1, color);
            }
            case CROWN -> {
                line(g, x, y, 2, 4, 4, 12, color);
                line(g, x, y, 4, 12, 12, 12, color);
                line(g, x, y, 12, 12, 14, 4, color);
                line(g, x, y, 14, 4, 10, 7, color);
                line(g, x, y, 10, 7, 8, 2, color);
                line(g, x, y, 8, 2, 6, 7, color);
                line(g, x, y, 6, 7, 2, 4, color);
            }
            case SETTINGS -> {
                for (int row = 0; row < 3; row++) {
                    int yy = 3 + row * 5, knob = row == 1 ? 10 : 5;
                    line(g, x, y, 2, yy, 14, yy, color);
                    box(g, x, y, knob - 1, yy - 1, 2, 2, color);
                }
            }
            case BOOK -> {
                box(g, x, y, 2, 2, 12, 12, color);
                line(g, x, y, 7, 2, 7, 14, color);
                line(g, x, y, 10, 5, 12, 5, color);
            }
            case EVENTS -> {
                box(g, x, y, 2, 3, 12, 11, color);
                line(g, x, y, 2, 6, 14, 6, color);
                line(g, x, y, 5, 1, 5, 4, color);
                line(g, x, y, 11, 1, 11, 4, color);
                box(g, x, y, 5, 9, 2, 2, color);
            }
            case SURVEY -> {
                box(g, x, y, 3, 2, 10, 12, color);
                line(g, x, y, 6, 5, 10, 5, color);
                line(g, x, y, 6, 8, 10, 8, color);
                line(g, x, y, 6, 11, 10, 11, color);
            }
            case REPORT, ADMIN -> {
                line(g, x, y, 2, 3, 8, 1, color);
                line(g, x, y, 8, 1, 14, 3, color);
                line(g, x, y, 14, 3, 13, 10, color);
                line(g, x, y, 13, 10, 8, 14, color);
                line(g, x, y, 8, 14, 3, 10, color);
                line(g, x, y, 3, 10, 2, 3, color);
                line(g, x, y, 8, 4, 8, 8, color);
                line(g, x, y, 8, 11, 8, 11, color);
            }
            case HOME -> {
                line(g, x, y, 1, 7, 8, 1, color);
                line(g, x, y, 8, 1, 15, 7, color);
                box(g, x, y, 3, 7, 10, 7, color);
                box(g, x, y, 7, 10, 3, 4, color);
            }
            case GAME -> {
                box(g, x, y, 1, 4, 14, 9, color);
                line(g, x, y, 3, 8, 7, 8, color);
                line(g, x, y, 5, 6, 5, 10, color);
                line(g, x, y, 11, 7, 11, 7, color);
                line(g, x, y, 13, 10, 13, 10, color);
            }
            case BUILD -> {
                box(g, x, y, 2, 2, 12, 12, color);
                line(g, x, y, 2, 6, 14, 6, color);
                line(g, x, y, 2, 10, 14, 10, color);
                line(g, x, y, 8, 2, 8, 6, color);
                line(g, x, y, 5, 6, 5, 10, color);
                line(g, x, y, 11, 6, 11, 10, color);
                line(g, x, y, 8, 10, 8, 14, color);
            }
            case COMMAND -> {
                line(g, x, y, 2, 4, 6, 8, color);
                line(g, x, y, 6, 8, 2, 12, color);
                line(g, x, y, 8, 12, 14, 12, color);
            }
            case PORTAL -> {
                box(g, x, y, 3, 1, 10, 14, color);
                box(g, x, y, 6, 4, 4, 11, color);
            }
        }
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, int left, int top, int width, int height, int color) {
        YzuiTheme.border(g, x + left, y + top, width + 1, height + 1, 0, color);
    }

    private static void line(GuiGraphicsExtractor g, int x, int y, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : i / (float) steps;
            int xx = x + Math.round(x1 + (x2 - x1) * t);
            int yy = y + Math.round(y1 + (y2 - y1) * t);
            g.fill(xx, yy, xx + 1, yy + 1, color);
        }
    }
}
