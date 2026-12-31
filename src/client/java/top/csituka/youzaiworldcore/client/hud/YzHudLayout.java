package top.csituka.youzaiworldcore.client.hud;

import net.minecraft.util.Mth;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;

/**
 * YZHUD 各组件共享的独立布局与颜色工具。
 */
public final class YzHudLayout {

    /** HUD 与屏幕边缘的最小间距。 */
    public static final int SCREEN_MARGIN = 2;

    /** 卡片边距、格子与行高均使用缩放前的 GUI 单位，编辑器和实际绘制共用。 */
    public static final int PADDING = 6;
    public static final int CELL = 20;
    public static final int GAP = 2;
    public static final int COLUMNS = 9;
    public static final int INVENTORY_ROWS = 3;
    public static final int ARMOR_ROWS = 12;
    public static final int EFFECT_ROWS = 13;
    public static final int EFFECT_HEIGHT = 23;
    public static final int TEXT_GAP = 6;
    static final int ARMOR_TEXT_WIDTH = 26;
    private static final int PANEL_GAP = 4;
    static final int HOTBAR_CELL = 18;
    static final int HOTBAR_WIDTH = grid(COLUMNS, HOTBAR_CELL);
    static final int OFFHAND_SIZE = 22;
    static final int OFFHAND_GAP = 3;
    // 两排状态条中最高的盔甲数值底色距屏幕底边 62 + 10 + 1。
    private static final int STATUS_HEIGHT = 73;

    private static final Geometry INVENTORY = new Geometry(
            grid(COLUMNS, CELL), grid(INVENTORY_ROWS, CELL), SCREEN_MARGIN, SCREEN_MARGIN,
            HorizontalAnchor.LEFT, VerticalAnchor.GRID_BOTTOM);
    private static final Geometry ARMOR = new Geometry(
            grid(1, CELL) + TEXT_GAP + ARMOR_TEXT_WIDTH, grid(ARMOR_ROWS, CELL),
            SCREEN_MARGIN, SCREEN_MARGIN + PANEL_GAP, HorizontalAnchor.LEFT, VerticalAnchor.ABOVE_INVENTORY);
    private static final Geometry EFFECTS = new Geometry(
            INVENTORY.width - ARMOR.width - PANEL_GAP, grid(EFFECT_ROWS, EFFECT_HEIGHT),
            SCREEN_MARGIN + PANEL_GAP, ARMOR.verticalOffset, HorizontalAnchor.AFTER_ARMOR, VerticalAnchor.ABOVE_INVENTORY);
    private static final Geometry SCOREBOARD = new Geometry(
            180, 221, 4, 0, HorizontalAnchor.RIGHT, VerticalAnchor.CENTER);
    private static final Geometry MUSIC = new Geometry(
            204, 58, SCREEN_MARGIN, SCREEN_MARGIN, HorizontalAnchor.LEFT, VerticalAnchor.TOP);

    private static final Geometry GUIDE_BOOK = new Geometry(
            240, 88, 72, 80, HorizontalAnchor.LEFT_CLAMPED, VerticalAnchor.TOP);

    private static int grid(int count, int size) {
        return 2 * PADDING + count * size + (count - 1) * GAP;
    }

    private YzHudLayout() {
    }

    /** @return 指定组件的最大布局宽度 */
    public static int componentWidth(YzHudComponent component) {
        if (component == YzHudComponent.CHAT) return chatDimension(true);
        if (component == YzHudComponent.SCOREBOARD)
            return ScoreboardSidebarRenderer.previewWidth();
        return geometry(component).width();
    }

    /** 实际绘制和预览共用的缩放，手动锁定的尺寸优先。 */
    public static float componentScale(YzHudComponent component) {
        float scale = YzHudSettings.getScale(component);
        if (YzHudSettings.isScaleLocked(component)) return scale;
        return switch (component) {
            case INVENTORY, ARMOR, EFFECTS -> scale * gridPlacement().scale();
            default -> scale;
        };
    }

    // 在热键栏左侧或状态条上方放置三块面板，选择能保留较大字号的方案。
    private static GridPlacement gridPlacement() {
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        int available = window.getGuiScaledHeight() - 2 * SCREEN_MARGIN - PANEL_GAP;
        int height = INVENTORY.height + EFFECTS.height;
        int leftSpace = (window.getGuiScaledWidth() - HOTBAR_WIDTH) / 2
                - OFFHAND_SIZE - OFFHAND_GAP - PANEL_GAP - SCREEN_MARGIN;
        float beside = Math.min(1f, Math.min((float) leftSpace / INVENTORY.width, (float) available / height));
        int lift = STATUS_HEIGHT + PANEL_GAP - SCREEN_MARGIN;
        float above = Math.min(1f, (float) Math.max(1, available - lift) / height);
        return beside >= above ? new GridPlacement(beside, 0) : new GridPlacement(above, lift);
    }

    private record GridPlacement(float scale, int lift) { }

    public static int scaledWidth(YzHudComponent component) {
        return Math.max(1, Math.round(componentWidth(component) * componentScale(component)));
    }

    public static int scaledHeight(YzHudComponent component) {
        return Math.max(1, Math.round(componentHeight(component) * componentScale(component)));
    }

    /** @return 指定组件的最大布局高度 */
    public static int componentHeight(YzHudComponent component) {
        if (component == YzHudComponent.CHAT) return chatDimension(false);
        if (component == YzHudComponent.SCOREBOARD)
            return ScoreboardSidebarRenderer.previewHeight();
        return geometry(component).height();
    }

    /** @return 指定组件在当前 GUI 中的实际左边界 */
    public static int componentLeft(YzHudComponent component, int guiWidth) {
        return componentLeft(component, guiWidth, scaledWidth(component));
    }

    /**
     * 按组件当前实际宽度取得左边界，供动态尺寸 HUD 使用。
     *
     * @param component      HUD 组件
     * @param guiWidth       当前 GUI 宽度
     * @param componentWidth 组件当帧实际宽度
     * @return 应用归一化位置后的左边界
     */
    public static int componentLeft(
            YzHudComponent component, int guiWidth, int componentWidth) {
        if (YzHudSettings.isScaleLocked(component)) {
            return Math.clamp(YzHudSettings.lockedLeft(component), SCREEN_MARGIN,
                    Math.max(SCREEN_MARGIN, guiWidth - componentWidth - SCREEN_MARGIN));
        }
        Geometry geometry = geometry(component);
        return defaultLeft(geometry, guiWidth, componentWidth)
                + translationX(component, guiWidth, componentWidth);
    }

    /** @return 指定组件在当前 GUI 中的实际上边界 */
    public static int componentTop(YzHudComponent component, int guiHeight) {
        return componentTop(component, guiHeight, scaledHeight(component));
    }

    /**
     * 按组件当前实际高度取得上边界，供动态尺寸 HUD 使用。
     *
     * @param component       HUD 组件
     * @param guiHeight       当前 GUI 高度
     * @param componentHeight 组件当帧实际高度
     * @return 应用归一化位置后的上边界
     */
    public static int componentTop(
            YzHudComponent component, int guiHeight, int componentHeight) {
        if (YzHudSettings.isScaleLocked(component)) {
            return Math.clamp(YzHudSettings.lockedTop(component), SCREEN_MARGIN,
                    Math.max(SCREEN_MARGIN, guiHeight - componentHeight - SCREEN_MARGIN));
        }
        Geometry geometry = geometry(component);
        return defaultTop(geometry, guiHeight, componentHeight)
                + translationY(component, guiHeight, componentHeight);
    }

    /** @return 相对指定组件默认位置的水平平移量 */
    public static int translationX(YzHudComponent component, int guiWidth) {
        return translationX(component, guiWidth, scaledWidth(component));
    }

    /** @return 指定实际宽度下相对组件默认位置的水平平移量 */
    public static int translationX(
            YzHudComponent component, int guiWidth, int componentWidth) {
        Geometry geometry = geometry(component);
        int defaultLeft = defaultLeft(geometry, guiWidth, componentWidth);
        int leftDistance = Math.max(0, defaultLeft - SCREEN_MARGIN);
        int rightDistance = Math.max(0, guiWidth - SCREEN_MARGIN
                - componentWidth - defaultLeft);
        return translation(YzHudSettings.getPositionX(component),
                leftDistance, rightDistance);
    }

    /** @return 相对指定组件默认位置的垂直平移量 */
    public static int translationY(YzHudComponent component, int guiHeight) {
        return translationY(component, guiHeight, scaledHeight(component));
    }

    /** @return 指定实际高度下相对组件默认位置的垂直平移量 */
    public static int translationY(
            YzHudComponent component, int guiHeight, int componentHeight) {
        Geometry geometry = geometry(component);
        int defaultTop = defaultTop(geometry, guiHeight, componentHeight);
        int topDistance = Math.max(0, defaultTop - SCREEN_MARGIN);
        int bottomDistance = Math.max(0, guiHeight - SCREEN_MARGIN
                - componentHeight - defaultTop);
        return translation(YzHudSettings.getPositionY(component),
                topDistance, bottomDistance);
    }

    /** 把目标左边界换算为指定组件的归一化水平位移。 */
    public static double positionXFromLeft(
            YzHudComponent component, int guiWidth, double targetLeft) {
        return positionXFromLeft(component, guiWidth, scaledWidth(component), targetLeft);
    }

    public static double positionXFromLeft(
            YzHudComponent component, int guiWidth, int componentWidth, double targetLeft) {
        Geometry geometry = geometry(component);
        int defaultLeft = defaultLeft(geometry, guiWidth, componentWidth);
        int leftDistance = Math.max(0, defaultLeft - SCREEN_MARGIN);
        int rightDistance = Math.max(0, guiWidth - SCREEN_MARGIN - componentWidth - defaultLeft);
        return normalizedPosition(targetLeft - defaultLeft,
                leftDistance, rightDistance);
    }

    /** 把目标上边界换算为指定组件的归一化垂直位移。 */
    public static double positionYFromTop(
            YzHudComponent component, int guiHeight, double targetTop) {
        return positionYFromTop(component, guiHeight, scaledHeight(component), targetTop);
    }

    public static double positionYFromTop(
            YzHudComponent component, int guiHeight, int componentHeight, double targetTop) {
        Geometry geometry = geometry(component);
        int defaultTop = defaultTop(geometry, guiHeight, componentHeight);
        int topDistance = Math.max(0, defaultTop - SCREEN_MARGIN);
        int bottomDistance = Math.max(0, guiHeight - SCREEN_MARGIN - componentHeight - defaultTop);
        return normalizedPosition(targetTop - defaultTop,
                topDistance, bottomDistance);
    }

    /** 把现有 ARGB 颜色的 Alpha 乘以 YZHUD 透明度。 */
    public static int applyOpacity(int color) {
        return applyOpacity(color, YzHudSettings.getOpacity());
    }

    /** 把现有 ARGB 颜色的 Alpha 乘以指定透明度。 */
    public static int applyOpacity(int color, float opacity) {
        int alpha = Math.round((color >>> 24) * Mth.clamp(opacity, 0.0F, 1.0F));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static int translation(double position, int negativeDistance, int positiveDistance) {
        int distance = position < 0.0D ? negativeDistance : positiveDistance;
        return (int) Math.round(position * distance);
    }

    private static double normalizedPosition(
            double translation, int negativeDistance, int positiveDistance) {
        if (translation < 0.0D) {
            return negativeDistance == 0
                    ? 0.0D
                    : Mth.clamp(translation / negativeDistance, -1.0D, 0.0D);
        }
        return positiveDistance == 0
                ? 0.0D
                : Mth.clamp(translation / positiveDistance, 0.0D, 1.0D);
    }

    public static int defaultLeft(YzHudComponent component, int guiWidth, int componentWidth) {
        return defaultLeft(geometry(component), guiWidth, componentWidth);
    }

    private static int defaultLeft(
            Geometry geometry, int guiWidth, int componentWidth) {
        return switch (geometry.horizontalAnchor()) {
            case LEFT -> geometry.horizontalOffset();
            case AFTER_ARMOR -> geometry.horizontalOffset() + Math.round(ARMOR.width * gridPlacement().scale());
            case LEFT_CLAMPED -> Math.min(geometry.horizontalOffset(),
                    Math.max(SCREEN_MARGIN, guiWidth - componentWidth - SCREEN_MARGIN));
            case RIGHT -> guiWidth - geometry.horizontalOffset() - componentWidth;
        };
    }

    public static int defaultTop(YzHudComponent component, int guiHeight, int componentHeight) {
        return defaultTop(geometry(component), guiHeight, componentHeight);
    }

    private static int defaultTop(
            Geometry geometry, int guiHeight, int componentHeight) {
        return switch (geometry.verticalAnchor()) {
            case TOP -> geometry.verticalOffset();
            case BOTTOM -> guiHeight - componentHeight - geometry.verticalOffset();
            case GRID_BOTTOM, ABOVE_INVENTORY -> {
                GridPlacement grid = gridPlacement();
                int below = geometry.verticalAnchor() == VerticalAnchor.ABOVE_INVENTORY
                        ? Math.round(INVENTORY.height * grid.scale()) : 0;
                yield guiHeight - grid.lift() - componentHeight - geometry.verticalOffset() - below;
            }
            case CENTER -> (guiHeight - componentHeight) / 2 + geometry.verticalOffset();
        };
    }

    private static Geometry geometry(YzHudComponent component) {
        return switch (component) {
            case INVENTORY -> INVENTORY;
            case ARMOR -> ARMOR;
            case EFFECTS -> EFFECTS;
            case SCOREBOARD -> SCOREBOARD;
            case MUSIC -> MUSIC;
            case GUIDE_BOOK -> GUIDE_BOOK;
            case CHAT -> new Geometry(chatDimension(true), chatDimension(false), 8, 60, HorizontalAnchor.LEFT, VerticalAnchor.BOTTOM);
            case MINIMAP -> new Geometry(
                    top.csituka.youzaiworldcore.client.map.MapRenderer.cardWidth(),
                    top.csituka.youzaiworldcore.client.map.MapRenderer.cardHeight(),
                    6, 6, HorizontalAnchor.RIGHT, VerticalAnchor.TOP);
        };
    }

    private static int chatDimension(boolean horizontal) {
        float scale = YzHudSettings.getScale(YzHudComponent.CHAT);
        var window = net.minecraft.client.Minecraft.getInstance().getWindow();
        int available = Math.max(24, (horizontal ? window.getGuiScaledWidth() : window.getGuiScaledHeight()) - 16);
        int requested = horizontal ? top.csituka.youzaiworldcore.client.config.ChatHudSettings.width()
                : top.csituka.youzaiworldcore.client.config.ChatHudSettings.height();
        int physical = Math.clamp(Math.round(requested * scale), Math.min(horizontal ? 160 : 120, available), available);
        return Math.max(1, Math.round(physical / scale));
    }

    private enum HorizontalAnchor {
        LEFT,
        LEFT_CLAMPED,
        AFTER_ARMOR,
        RIGHT
    }

    private enum VerticalAnchor {
        TOP,
        BOTTOM,
        GRID_BOTTOM,
        ABOVE_INVENTORY,
        CENTER
    }

    private record Geometry(
            int width, int height,
            int horizontalOffset, int verticalOffset,
            HorizontalAnchor horizontalAnchor, VerticalAnchor verticalAnchor) {
    }
}
