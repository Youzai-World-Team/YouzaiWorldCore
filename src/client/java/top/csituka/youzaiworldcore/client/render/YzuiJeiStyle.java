package top.csituka.youzaiworldcore.client.render;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * JEI 的客户端主题入口，读取已有 YZUI 外观设置，不增加独立配置。
 * 保留布局、配方插件绘制、排除区域和原有输入协议，不参与服务端权限或网络操作。
 */
public final class YzuiJeiStyle {
    private static final ThreadLocal<Boolean> CONTENT = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<List<Bounds>> EXCLUSIONS = ThreadLocal.withInitial(List::of);

    /** JEI 原有布局坐标，用于扣除插件占用的绘制区域。 */
    public record Bounds(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
    }

    private YzuiJeiStyle() { }

    /** 玩家与世界均存在时，才允许依赖注册表的配方窗口继续绘制。 */
    public static boolean inGame() {
        Minecraft client = Minecraft.getInstance();
        return client != null && client.player != null && client.level != null;
    }

    /** 仅在游戏内开启 YZUI 时替换 JEI 外观。 */
    public static boolean enabled() {
        return YzuiTheme.enabled() && inGame();
    }

    /** 当前调用是否处于配方正文或补全弹层的文字绘制作用域。 */
    public static boolean content() { return CONTENT.get(); }

    /** 开始文字作用域，并返回嵌套前的状态。 */
    public static boolean beginContent() {
        boolean previous = content();
        CONTENT.set(enabled());
        return previous;
    }

    /** 在 finally 中恢复上一层文字作用域，最外层结束时移除线程状态。 */
    public static void restoreContent(boolean previous) {
        if (previous) CONTENT.set(true);
        else CONTENT.remove();
    }

    /** 保存 JEI 已计算的插件排除区域，返回之前的不可变区域列表。 */
    public static List<Bounds> beginExclusions(List<Bounds> bounds) {
        List<Bounds> previous = EXCLUSIONS.get();
        EXCLUSIONS.set(List.copyOf(bounds));
        return previous;
    }

    /** 在 finally 中恢复上一层排除区域，不留下跨窗口的绘制状态。 */
    public static void restoreExclusions(List<Bounds> previous) {
        if (previous.isEmpty()) EXCLUSIONS.remove();
        else EXCLUSIONS.set(previous);
    }

    /** 不重新计算 JEI 布局；只将原有排除矩形从主题底板的绘制范围中扣除。 */
    public static List<Bounds> visibleParts(Bounds area, List<Bounds> exclusions) {
        if (area == null || !valid(area.x, area.y, area.width, area.height)) return List.of();
        List<Bounds> parts = List.of(area);
        if (exclusions == null) return parts;
        for (Bounds excluded : exclusions) {
            if (excluded == null || !valid(excluded.x, excluded.y, excluded.width, excluded.height)) continue;
            List<Bounds> next = new ArrayList<>();
            for (Bounds part : parts) {
                int left = Math.max(part.x, excluded.x), top = Math.max(part.y, excluded.y);
                int right = Math.min(part.right(), excluded.right()), bottom = Math.min(part.bottom(), excluded.bottom());
                if (left >= right || top >= bottom) {
                    next.add(part);
                    continue;
                }
                add(next, part.x, part.y, part.width, top - part.y);
                add(next, part.x, bottom, part.width, part.bottom() - bottom);
                add(next, part.x, top, left - part.x, bottom - top);
                add(next, right, top, part.right() - right, bottom - top);
            }
            parts = next;
            if (parts.isEmpty()) break;
        }
        return parts;
    }

    private static void add(List<Bounds> parts, int x, int y, int width, int height) {
        if (width > 0 && height > 0) parts.add(new Bounds(x, y, width, height));
    }

    private static void outsideExclusions(GuiGraphicsExtractor g, int x, int y, int w, int h, Runnable draw) {
        List<Bounds> excluded = EXCLUSIONS.get();
        if (excluded.isEmpty()) {
            draw.run();
            return;
        }
        for (Bounds part : visibleParts(new Bounds(x, y, w, h), excluded)) {
            g.enableScissor(part.x, part.y, part.right(), part.bottom());
            try {
                draw.run();
            } finally {
                g.disableScissor();
            }
        }
    }

    /** JEI 和可选 MezzConfig GUI 共用的可伸缩背景；未知插件资源继续原样绘制。 */
    public static boolean scalable(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        if (!enabled() || g == null || sprite == null || !valid(x, y, w, h)) return false;
        String namespace = sprite.getNamespace(), path = sprite.getPath();
        if (!namespace.equals("jei") && !namespace.equals("mezz_config")) return false;
        if (namespace.equals("mezz_config")) {
            return configSprite(g, path, x, y, w, h);
        }
        switch (path) {
            case "gui_background_v2", "single_recipe_background_v2", "interactive_ingredient_tooltip_background",
                    "recipe_preview_background_v2", "completion_overlay_background" -> YzuiTheme.card(g, x, y, w, h);
            case "ingredient_list_background_v2", "bookmark_list_background_v2" ->
                outsideExclusions(g, x, y, w, h, () -> YzuiTheme.card(g, x, y, w, h));
            case "ingredient_list_slot_background_v2", "bookmark_list_slot_background_v2" ->
                outsideExclusions(g, x, y, w, h, () -> grid(g, x, y, w, h));
            case "recipe_catalyst_slot_background_v2" -> grid(g, x, y, w, h);
            case "catalyst_tab_v2", "recipe_options_tab_v2", "search_background_v2" -> area(g, x, y, w, h);
            case "scrollbar_background_v2" -> RoundedRect.fill(g, x, y, w, h, 3, YzuiTheme.surfaceLow());
            case "scrollbar_marker_v2" -> RoundedRect.fill(g, x, y, w, h, 3, YzuiTheme.primary());
            case "button_disabled_v2", "button_enabled_v2", "button_highlight_v2", "button_pressed_v2",
                    "button_pressed_highlight_v2" -> button(g, path, x, y, w, h);
            case "exclusion_area_shadow" -> YzuiTheme.border(g, x, y, w, h, 4, YzuiTheme.alpha(YzuiTheme.outline(), 0.3f));
            default -> { return false; }
        }
        return true;
    }

    private static boolean configSprite(GuiGraphicsExtractor g, String path, int x, int y, int w, int h) {
        switch (path) {
            case "gui_background" -> YzuiTheme.card(g, x, y, w, h);
            case "search_background" -> area(g, x, y, w, h);
            case "scrollbar_background" -> RoundedRect.fill(g, x, y, w, h, 3, YzuiTheme.surfaceLow());
            case "scrollbar_marker" -> RoundedRect.fill(g, x, y, w, h, 3, YzuiTheme.primary());
            case "mod_tab_selected", "mod_tab_unselected" -> tab(g, x, y, w, h, path.equals("mod_tab_selected"));
            case "button_disabled", "button_enabled", "button_highlight", "button_pressed", "button_pressed_highlight" ->
                button(g, path, x, y, w, h);
            default -> { return false; }
        }
        return true;
    }

    private static boolean valid(int x, int y, int w, int h) {
        return w > 0 && h > 0 && w <= 16384 && h <= 16384 && Math.abs((long) x) <= 16384 && Math.abs((long) y) <= 16384;
    }

    private static void grid(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        // JEI 底纹在 18 像素格中只画 16 像素内容，避免逐格高亮和过重描边。
        int columns = Math.min(256, (w + 17) / 18), rows = Math.min(256, (h + 17) / 18);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int slotX = x + column * 18 + 1, slotY = y + row * 18 + 1;
                int slotWidth = Math.min(16, x + w - slotX), slotHeight = Math.min(16, y + h - slotY);
                if (slotWidth > 0 && slotHeight > 0) {
                    RoundedRect.fill(g, slotX, slotY, slotWidth, slotHeight, 3, YzuiTheme.alpha(YzuiTheme.slot(), 0.55f));
                }
            }
        }
    }

    private static void area(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        RoundedRect.fill(g, x, y, w, h, 4, YzuiTheme.surfaceLow());
        YzuiTheme.border(g, x, y, w, h, 4, YzuiTheme.outlineVariant());
    }

    private static void button(GuiGraphicsExtractor g, String path, int x, int y, int w, int h) {
        boolean enabled = !path.contains("disabled"), hovered = path.contains("highlight"), pressed = path.contains("pressed");
        YzuiTheme.button(g, x, y, w, h, hovered ? 1f : 0f, hovered, enabled, 1f,
                pressed ? YzuiTheme.ButtonStyle.FILLED : YzuiTheme.ButtonStyle.TONAL);
    }

    private static void tab(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean selected) {
        RoundedRect.fill(g, x, y, w, h, 4, selected ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceLow());
        YzuiTheme.border(g, x, y, w, h, 4, selected ? YzuiTheme.primary() : YzuiTheme.outlineVariant());
    }

    /** 仅处理完整静态图标；动画裁切、流体、真实颜色及未知配方插件图标保持原样。 */
    public static boolean sprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        if (!enabled() || g == null || sprite == null || !valid(x, y, w, h)) return false;
        String namespace = sprite.getNamespace(), path = sprite.getPath();
        if (!namespace.equals("jei") && !namespace.equals("mezz_config")) return false;
        switch (path) {
            case "slot", "output_slot" -> {
                int padding = path.equals("output_slot") ? 5 : 1;
                if (w <= padding * 2 || h <= padding * 2) return false;
                YzuiTheme.drawSlot(g, x + padding, y + padding, w - padding * 2, h - padding * 2, 3, false,
                        path.equals("output_slot") ? YzuiTheme.SlotStyle.RESULT : YzuiTheme.SlotStyle.NORMAL);
            }
            case "tab_selected", "tab_unselected" -> tab(g, x, y, w, h, path.equals("tab_selected"));
            case "icons/arrow_next_v2", "icons/arrow_previous_v2", "icons/arrow_up", "icons/arrow_down" -> {
                int direction = path.contains("previous") || path.endsWith("_up") ? -1 : 1;
                int cx = x + w / 2, cy = y + h / 2;
                for (int offset = -2; offset <= 2; offset++) {
                    int d = direction * (2 - Math.abs(offset));
                    if (path.endsWith("_up") || path.endsWith("_down")) g.fill(cx + offset, cy + d, cx + offset + 1, cy + d + 2, YzuiTheme.text());
                    else g.fill(cx + d, cy + offset, cx + d + 2, cy + offset + 1, YzuiTheme.text());
                }
            }
            case "recipe_arrow" -> {
                g.fill(x + 2, y + h / 2 - 1, x + w - 5, y + h / 2 + 1, YzuiTheme.textMuted());
                for (int offset = -4; offset <= 4; offset++) {
                    int end = x + w - Math.abs(offset);
                    g.fill(end - 2, y + h / 2 + offset, end, y + h / 2 + offset + 1, YzuiTheme.textMuted());
                }
            }
            case "recipe_plus_sign", "icons/recipe_transfer" -> {
                g.fill(x + w / 2 - 1, y + 2, x + w / 2 + 1, y + h - 2, YzuiTheme.text());
                g.fill(x + 2, y + h / 2 - 1, x + w - 2, y + h / 2 + 1, YzuiTheme.text());
            }
            default -> { return false; }
        }
        return true;
    }

    /** 返回 null 表示沿用 JEI/资源包原色；保留调试、编辑和物品本身的语义色。 */
    public static Integer color(String key) {
        return switch (key) {
            case "ANVIL_EXPERIENCE_COST_TEXT", "GRINDSTONE_EXPERIENCE_REWARD_TEXT" -> YzuiTheme.success();
            case "ANVIL_EXPERIENCE_COST_ERROR_TEXT", "SEARCH_FIELD_ERROR_TEXT", "INGREDIENT_RENDER_ERROR_TEXT" -> YzuiTheme.error();
            case "RECIPE_CATEGORY_TITLE_TEXT" -> YzuiTheme.primary();
            case "RECIPE_TEXT_WIDGET_TEXT", "RECIPE_SCROLL_BOX_TEXT", "TAG_INFORMATION_TEXT", "SEARCH_FIELD_TEXT", "PAGE_NAVIGATION_TEXT",
                    "RECIPE_CATEGORY_ICON_TEXT" -> YzuiTheme.text();
            case "RECIPE_BREWING_STEPS_TEXT", "RECIPE_COMPOSTING_CHANCE_TEXT", "RECIPE_COOKING_EXPERIENCE_TEXT", "RECIPE_COOKING_TIME_TEXT",
                    "RECIPE_FUEL_SMELT_COUNT_TEXT", "TAG_INFORMATION_IDENTIFIER_TEXT", "TAG_CONTENT_TOOLTIP_COUNT_TEXT" -> YzuiTheme.textMuted();
            case "LOOKUP_HISTORY_LINE" -> YzuiTheme.outline();
            case "PAGE_NAVIGATION_BACKGROUND" -> YzuiTheme.surfaceLow();
            case "INTERACTIVE_INGREDIENT_TOOLTIP_SCREEN_DIM" -> YzuiTheme.scrim();
            case "GHOST_INGREDIENT_DRAG_TARGET_HIGHLIGHT", "BOOKMARK_DRAG_PAGE_FLIP_HINT" -> YzuiTheme.alpha(YzuiTheme.primary(), 0.20f);
            case "GHOST_INGREDIENT_DRAG_HOVER_HIGHLIGHT", "BOOKMARK_DRAG_PAGE_FLIP_HIGHLIGHT" -> YzuiTheme.alpha(YzuiTheme.primary(), 0.38f);
            case "RECIPE_TRANSFER_MISSING_SLOT_HIGHLIGHT" -> YzuiTheme.alpha(YzuiTheme.error(), 0.4f);
            case "RECIPE_TRANSFER_BUTTON_HIGHLIGHT" -> YzuiTheme.alpha(YzuiTheme.warning(), 0.4f);
            default -> null;
        };
    }

    /** 配置页共用色板；返回 null 时保留预览、棋盘或未知语义的原色。 */
    public static Integer configColor(String key) {
        if (key.startsWith("COLOR_SWATCH_") || key.contains("CHECKER") || key.contains("SHADOW")) return null;
        if (key.contains("INVALID") || key.contains("ERROR")) return YzuiTheme.error();
        if (key.contains("CONFLICT") || key.contains("LISTENING")) return YzuiTheme.warning();
        if (key.equals("QUICK_MENU_SCREEN_DIM")) return YzuiTheme.scrim();
        if (key.equals("DISABLED_BUTTON_ICON_TINT")) return YzuiTheme.textMuted();
        if (key.contains("TEXT") || key.endsWith("_HINT")) {
            if (key.contains("DISABLED") || key.contains("SECONDARY") || key.contains("EMPTY") || key.endsWith("_HINT")) return YzuiTheme.textMuted();
            return key.contains("TITLE") || key.startsWith("SECTION_HEADER") ? YzuiTheme.primary() : YzuiTheme.text();
        }
        if (key.endsWith("_BORDER_DARK") || key.endsWith("_BORDER_LIGHT") || key.endsWith("_BORDER") || key.endsWith("_DIVIDER")) return YzuiTheme.outlineVariant();
        if (key.contains("SCROLLBAR") || key.endsWith("_RANGE_FILL") || key.endsWith("_ACCENT")) return key.endsWith("_TRACK") ? YzuiTheme.surfaceLow() : YzuiTheme.primary();
        if (key.contains("HOVER") || key.contains("SELECTED") || key.contains("DROP_TARGET")) return YzuiTheme.alpha(YzuiTheme.primaryContainer(), 0.7f);
        if (key.equals("PENDING_CHANGES_BACKGROUND")) return YzuiTheme.scrim();
        if (key.endsWith("_BACKGROUND") || key.contains("ROW_STRIPE") || key.endsWith("_UNDERLAY")) return YzuiTheme.surfaceLow();
        return null;
    }

    /** JEI 搜索补全与位置选择器没有调色板入口，按原始语义色逐项替换。 */
    public static int popupColor(int color) {
        if (!enabled()) return color;
        return switch (color) {
            case -12566368, -13551034 -> YzuiTheme.primaryContainer();
            case -12566464, -267382248, -1441129180 -> YzuiTheme.surfaceLow();
            case -8355712, -7359265, -13214846 -> YzuiTheme.primary();
            case -12094561 -> YzuiTheme.mix(YzuiTheme.primaryContainer(), YzuiTheme.primary(), 0.25f);
            case -14790784, -536870912, 0x45FFFFFF, 0x22FFFFFF -> YzuiTheme.outlineVariant();
            default -> color;
        };
    }
}
