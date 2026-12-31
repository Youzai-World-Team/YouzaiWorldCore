package top.csituka.youzaiworldcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.YzuiThemeMode;
import top.csituka.youzaiworldcore.client.config.YzuiVisualStyle;
import top.csituka.youzaiworldcore.client.screen.ChatHudSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.WelcomeGuideScreen;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen;
import top.csituka.youzaiworldcore.client.screen.YzuiSettingsPage;

/**
 * YZUI 共用的 MD3 绘制与配色入口。每次绘制读取当前主题，切换无需重新登录或重载资源。
 * 仅提供客户端视觉，不参与网络、权限和物品操作。
 */
public final class YzuiTheme {
    /** 页面卡片与标准物品格的圆角，供内嵌控件和分组轮廓对齐。 */
    public static final int CARD_RADIUS = 12;
    public static final int SLOT_RADIUS = 3;

    private static final int LIGHT_CONTROL_OUTLINE = 0xFF496258;
    private static final int LIGHT_DANGER_TEXT = 0xFF8D211B;

    public enum ButtonStyle {
        TONAL, FILLED, TEXT, DANGER
    }

    /** 物品格的视觉用途。 */
    public enum SlotStyle {
        NORMAL, ACCENT, RESULT
    }

    private YzuiTheme() {
    }

    /** 是否接管原版页面、HUD 和兼容界面。模组页面直接使用当前主题。 */
    public static boolean enabled() {
        return ClientExternalSettings.usesNewLayout();
    }

    /** 包括拥有独立布局的手册页面，只有 screen 包使用统一的缩放视口。 */
    public static boolean isModScreen(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith("top.csituka.youzaiworldcore.client.");
    }

    /** 只为当前页面的文字与物品计数应用主题，避免影响在该页背后绘制的原版 HUD。 */
    public static boolean styleContent() {
        return enabled() || isModScreen(YzuiViewport.renderingScreen());
    }

    /** 原版布局只替换按钮，保留原生的文字、输入框和页面布局。 */
    public static boolean styleButtons() {
        return ClientExternalSettings.isYzuiEnabled() || styleWidgets();
    }

    /** 输入和布局发生在绘制之外。绘制弹窗下层时优先使用实际绘制的页面。 */
    public static boolean styleWidgets() {
        if (enabled())
            return true;
        Screen screen = YzuiViewport.renderingScreen();
        if (screen == null) {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.gui == null)
                return false;
            screen = client.gui.screen();
        }
        return isModScreen(screen);
    }

    /** 遮罩上的强调色根据实际背景透明度校正。 */
    public static int pageAccent() {
        return settingsOverlay(YzuiViewport.renderingScreen()) ? surfaceText(primary()) : primary();
    }

    /** 保留有色文本的色相，并使其在当前提示卡片上具备足够对比度。 */
    public static int tooltipText(int color) {
        int rgb = color & 0xFFFFFF;
        int red = (rgb >>> 16) & 255, green = (rgb >>> 8) & 255, blue = rgb & 255;
        if (red == green && green == blue)
            return legacyText(color) & 0xFFFFFF;
        return surfaceText(color) & 0xFFFFFF;
    }

    /** 保留文本样式和色相，为服务器提供的有色名称补足卡片上的对比度。 */
    public static FormattedCharSequence readableText(FormattedCharSequence source, int foreground, int background) {
        return sink -> source.accept((index, style, codepoint) -> {
            if (style.getColor() == null)
                return sink.accept(index, style, codepoint);
            @SuppressWarnings("null")
            int color = style.getColor().getValue();
            int red = (color >>> 16) & 255, green = (color >>> 8) & 255, blue = color & 255;
            int adjusted = red == green && green == blue ? foreground : YzuiPalette.readable(color, background);
            return sink.accept(index, style.withColor(adjusted & 0xFFFFFF), codepoint);
        });
    }

    public static YzuiPalette palette() {
        return ClientExternalSettings.getYzuiTheme() == YzuiThemeMode.DARK
                ? YzuiPalette.DARK
                : YzuiPalette.LIGHT;
    }

    /** 浅色主题启用时使用专用的高对比控件样式。 */
    public static boolean light() {
        return palette() == YzuiPalette.LIGHT;
    }

    public static boolean frosted() {
        return ClientExternalSettings.getYzuiVisualStyle() == YzuiVisualStyle.FROSTED;
    }

    public static boolean minimal() {
        return ClientExternalSettings.getYzuiVisualStyle() == YzuiVisualStyle.MINIMAL;
    }

    /** 使用通用逻辑视口和背景绘制流程的页面，手册自行处理布局。 */
    public static boolean isCustomScreen(Screen screen) {
        return screen != null && screen.getClass().getName()
                .startsWith("top.csituka.youzaiworldcore.client.screen.");
    }

    /** 设置页、暂停菜单、统计、进度、引导与 Shift+F 菜单共享全屏主题遮罩。确认弹窗单独绘制卡片，HUD 布局编辑器需要直接预览世界。 */
    public static boolean settingsOverlay(Screen screen) {
        if (screen instanceof YzuiSettingsPage)
            return !YzuiBackdrop.isPopup(screen);
        if (screen instanceof PauseScreen pause)
            return enabled() && pause.showsPauseMenu();
        return screen instanceof MenuScreen
                || screen instanceof YouzaiWorldCoreSettingsScreen
                || screen instanceof ChatHudSettingsScreen
                || screen instanceof WelcomeGuideScreen;
    }

    /** 让遮罩与文字的对比度计算使用相同的实际透明度。 */
    static int settingsScrim() {
        return alpha(palette().surface(), visualStyle().settingsOpacity());
    }

    public static int background() {
        return palette().background();
    }

    public static YzuiVisualStyle visualStyle() {
        return ClientExternalSettings.getYzuiVisualStyle();
    }

    public static int surface() {
        return alpha(palette().surface(), visualStyle().surfaceOpacity());
    }

    public static int surfaceLow() {
        return alpha(palette().surfaceLow(), visualStyle().layerOpacity());
    }

    public static int surfaceHigh() {
        return alpha(palette().surfaceHigh(), visualStyle().layerOpacity());
    }

    public static int primary() {
        return palette().primary();
    }

    public static int onPrimary() {
        return palette().onPrimary();
    }

    public static int primaryContainer() {
        return palette().primaryContainer();
    }

    public static int onPrimaryContainer() {
        return palette().onPrimaryContainer();
    }

    public static int secondaryContainer() {
        return palette().secondaryContainer();
    }

    public static int text() {
        int color = palette().text();
        return menuContext() || settingsOverlay(YzuiViewport.renderingScreen()) ? surfaceText(color) : color;
    }

    public static int textMuted() {
        return surfaceText(palette().textMuted());
    }

    public static int outline() {
        return palette().outline();
    }

    public static int outlineVariant() {
        return palette().outlineVariant();
    }

    /** 交互控件在浅色表面上的实线边界。 */
    public static int controlOutline() {
        return light() ? LIGHT_CONTROL_OUTLINE : outline();
    }

    public static int error() {
        return surfaceText(palette().error());
    }

    public static int errorContainer() {
        return palette().errorContainer();
    }

    public static int success() {
        return surfaceText(palette().success());
    }

    public static int warning() {
        return surfaceText(palette().warning());
    }

    public static int info() {
        return surfaceText(palette().info());
    }

    public static int slot() {
        return alpha(palette().surfaceHigh(), visualStyle().layerOpacity());
    }

    public static int slotHover() {
        return alpha(mix(slot(), primaryContainer(), 0.28f), 0.66f);
    }

    /** 绘制普通物品格，调用方随后绘制物品及空槽图标。 */
    public static void drawSlot(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, boolean hovered) {
        drawSlot(g, x, y, w, h, radius, hovered, SlotStyle.NORMAL);
    }

    /** 普通格和特殊输出格都只改变圆角底色，悬停时不叠加描边。 */
    public static void drawSlot(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius,
            boolean hovered, SlotStyle style) {
        int r = Math.clamp(radius, SLOT_RADIUS, 5);
        boolean accent = style != SlotStyle.NORMAL;
        int fill = accent ? primaryContainer() : mix(palette().surfaceHigh(), text(), light() ? 0.045f : 0.025f);
        if (hovered)
            fill = mix(fill, primary(), 0.14f);
        RoundedRect.fill(g, x, y, w, h, r, alpha(fill, frosted() ? 0.76f : 0.92f));
    }

    public static int selection() {
        return alpha(primary(), 0.20f);
    }

    public static int scrim() {
        return frosted() ? 0x280B1912 : 0x480B1912;
    }

    private static float pageOpacity() {
        if (settingsOverlay(YzuiViewport.renderingScreen()))
            return visualStyle().settingsOpacity();
        return menuContext() ? YzuiMenuPanel.opacity() : visualStyle().surfaceOpacity();
    }

    private static int surfaceText(int color) {
        return palette().translucentText(color, pageOpacity());
    }

    /** 仅菜单绘制期间减轻控件底色，标题页、设置与物品栏继续使用原有样式。 */
    private static boolean menuContext() {
        return YzuiViewport.renderingScreen() instanceof top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen menu
                && menu.usesMenuOverlay() && !YzuiBackdrop.isPopup(YzuiViewport.renderingScreen());
    }

    /** 卡片上最不利的世界底色，供带独立颜色样式的文字统一校正。 */
    private static int textBackground() {
        int behind = YzuiPalette.luminance(palette().surface()) < 0.18 ? 0xFFFFFF : 0;
        return YzuiPalette.composite(palette().surface(), behind, pageOpacity());
    }

    public static int hudSurface() {
        return alpha(palette().surface(), visualStyle().hudPanelOpacity());
    }

    public static int hudSlot() {
        return alpha(palette().surfaceHigh(), visualStyle().hudSlotOpacity());
    }

    public static int hudSelected() {
        return alpha(primaryContainer(), visualStyle().hudSelectionOpacity());
    }

    public static int hudRow() {
        return alpha(palette().surfaceLow(), visualStyle().hudSlotOpacity());
    }

    /** 兼容旧按钮的显式文字色；中性色与状态色仍随主题即时变化。 */
    public static int legacyText(int color) {
        int rgb = color & 0xFFFFFF;
        if (rgb == 0xFFFFFF || rgb == 0 || rgb == 0x333333 || rgb == 0x404040
                || rgb == (YzuiPalette.LIGHT.text() & 0xFFFFFF)
                || rgb == (YzuiPalette.DARK.text() & 0xFFFFFF))
            return text();
        if (((rgb >> 16) & 255) == ((rgb >> 8) & 255) && ((rgb >> 8) & 255) == (rgb & 255)) {
            return textMuted();
        }
        if (rgb == 0xFF5555 || rgb == 0xFF4444
                || rgb == (YzuiPalette.LIGHT.error() & 0xFFFFFF)
                || rgb == (YzuiPalette.DARK.error() & 0xFFFFFF))
            return error();
        if (rgb == (YzuiPalette.LIGHT.primary() & 0xFFFFFF)
                || rgb == (YzuiPalette.DARK.primary() & 0xFFFFFF))
            return primary();
        return 0xFF000000 | rgb;
    }

    /** 尚无独立容器外壳的功能屏幕使用统一页面卡片，控件坐标由各屏幕管理。 */
    public static void screenCard(GuiGraphicsExtractor g, Screen screen) {
        if (!isCustomScreen(screen))
            return;
        if (screen instanceof top.csituka.youzaiworldcore.client.screen.YzHudSettingsScreen)
            return;
        if (settingsOverlay(screen))
            return;
        if (screen.getClass().getPackageName().equals("top.csituka.youzaiworldcore.client.screen.map"))
            return;
        String name = screen.getClass().getSimpleName();
        if (name.equals("YouzaiWorldCoreTestScreen"))
            return;
        if (name.startsWith("Yzu") || name.startsWith("Mail")
                || name.equals("FlyBeaconScreen") || name.equals("DecompositionTableScreen")
                || name.equals("CosmeticSettingsScreen")
                || name.equals("ConfigImportSuccessScreen") || name.equals("LoginScreen")
                || name.equals("RegisterScreen") || name.equals("RegistrationEmailScreen")
                || name.equals("PasswordResetScreen") || name.equals("AccountManagementScreen")
                || name.equals("TeleportAnchorNameScreen") || name.equals("WirelessRedstoneChannelScreen")
                || name.equals("LargeSignEditScreen") || name.equals("TeleportAnchorScreen")
                || name.equals("QuitConfirmationScreen")
                || name.equals("ForcedUpdateScreen") || name.equals("JoinBlockedScreen"))
            return;
        int w = Math.min(720, screen.width - 20);
        card(g, (screen.width - w) / 2, 8, w, screen.height - 16);
    }

    /** 替换透明度，RGB 保持不变。 */
    public static int alpha(int color, float opacity) {
        return (Math.round(Math.clamp(opacity, 0f, 1f) * 255f) << 24) | (color & 0xFFFFFF);
    }

    /** 叠乘透明度；动画和用户 HUD 设置不会把半透明底板重新变成实色。 */
    public static int multiplyAlpha(int color, float opacity) {
        return alpha(color, ((color >>> 24) / 255f) * opacity);
    }

    /** 同时插值四个颜色通道，适用于状态层和动画。 */
    public static int mix(int from, int to, float amount) {
        float t = Math.clamp(amount, 0f, 1f);
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255;
            int b = (to >>> shift) & 255;
            result |= Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    /** 全屏背景在内容矩阵之前绘制，避免模糊文字或让遮罩随页面移动。 */
    public static void backdrop(GuiGraphicsExtractor g) {
        YzuiBackdrop.render(g, Minecraft.getInstance().gui.screen(), 0f);
    }

    /** 页面表面通过色阶区分层次，所有预设共用无投影轮廓。 */
    public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        card(g, x, y, w, h, 1f);
    }

    public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        if (w <= 0 || h <= 0)
            return;
        int radius = Math.min(CARD_RADIUS, Math.min(w, h) / 2);
        RoundedRect.fill(g, x, y, w, h, radius, multiplyAlpha(surface(), opacity));
    }

    /** 通知等 HUD 卡片采用更通透的底板，不在世界画面上叠加模糊。 */
    public static void hudCard(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        int radius = Math.min(10, Math.min(w, h) / 2);
        RoundedRect.fill(g, x, y, w, h, radius, multiplyAlpha(hudSurface(), opacity));
    }

    /** 多行歌词、记分板等没有逐行文字底色的面板与 hudText 的对比度计算保持一致。 */
    public static void hudTextCard(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        int surface = alpha(palette().surface(), visualStyle().hudLabelOpacity());
        RoundedRect.fill(g, x, y, w, h, Math.min(10, Math.min(w, h) / 2), multiplyAlpha(surface, opacity));
    }

    /** 进度和剩余轨道之间留两像素，短段收缩圆角；保留各状态自己的动态配色。 */
    public static void hudProgress(GuiGraphicsExtractor g, int x, int y, int w, int h, float progress,
            int track, int fill) {
        float end = Math.clamp(progress, 0f, (float) w);
        float rest = end > 0 ? end + 2 : end;
        if (rest < w) RoundedRect.pill(g, x + rest, y, w - rest, h, track);
        if (end > 0) RoundedRect.pill(g, x, y, end, h, fill);
    }

    /** 游戏 HUD 与布局编辑器共用的物品格。 */
    public static void hudCell(GuiGraphicsExtractor g, int x, int y, int size, float opacity) {
        RoundedRect.fill(g, x, y, size, size, 5, multiplyAlpha(hudSlot(), opacity));
    }

    /** 连续的状态、记分板与奖励行只在组的外端使用大圆角。 */
    public static void hudListRow(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean first, boolean last, float opacity) {
        RoundedRect.panel(g, x, y, w, h, first ? 7 : 2, last ? 7 : 2, 0, multiplyAlpha(hudRow(), opacity));
    }

    /** 为状态数值提供紧凑底色，保留文字原坐标与相邻状态行的间距。 */
    public static void hudLabelBackground(GuiGraphicsExtractor g, Font font, int textWidth,
            int textX, int textY, float opacity) {
        if (opacity <= 0f || textWidth <= 0)
            return;
        RoundedRect.fill(g, textX - 3, textY - 1, textWidth + 6, font.lineHeight + 1, (font.lineHeight + 1) / 2,
                alpha(palette().surface(), visualStyle().hudLabelOpacity() * opacity));
    }

    /** 绘制带主题底色的 HUD 数值；透明度同时作用于文字和底色。 */
    @SuppressWarnings("null")
    public static void hudLabel(GuiGraphicsExtractor g, Font font, String text,
            int textX, int textY, int color, float opacity) {
        if (opacity <= 0f)
            return;
        hudLabelBackground(g, font, font.width(text), textX, textY, opacity);
        hudText(g, font, text, textX, textY, color, opacity);
    }

    @SuppressWarnings("null")
    public static void hudLabel(GuiGraphicsExtractor g, Font font, FormattedCharSequence text,
            int textX, int textY, int color, float opacity) {
        if (opacity <= 0f)
            return;
        hudLabelBackground(g, font, font.width(text), textX, textY, opacity);
        hudText(g, font, text, textX, textY, color, opacity);
    }

    /** 只绘制文字，HUD 数值、歌词和计分板可共用已有底色。 */
    @SuppressWarnings("null")
    public static void hudText(GuiGraphicsExtractor g, Font font, String text,
            int textX, int textY, int color, float opacity) {
        hudText(g, font, Component.literal(text).getVisualOrderText(), textX, textY, color, opacity);
    }

    @SuppressWarnings("null")
    public static void hudText(GuiGraphicsExtractor g, Font font, FormattedCharSequence text,
            int textX, int textY, int color, float opacity) {
        if (opacity <= 0f)
            return;
        int world = light() ? 0 : 0xFFFFFF;
        int background = YzuiPalette.composite(palette().surface(), world, visualStyle().hudLabelOpacity());
        color = (color & 0xFF000000) | (YzuiPalette.readable(color, background) & 0xFFFFFF);
        var readable = readableText(text, color, background);
        g.text(font, readable, textX, textY, multiplyAlpha(color, opacity), false);
    }

    /** 细描边与填充共用轮廓，高倍 GUI 缩放下避免边框过重。 */
    public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        RoundedRect.stroke(g, x, y, w, h, radius, 0.6f, color);
    }

    /** 地图轮廓始终保留圆角。 */
    public static void borderRound(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        RoundedRect.stroke(g, x, y, w, h, radius, 1f, color);
    }

    public static int buttonText(ButtonStyle style, boolean enabled) {
        if (!enabled)
            return textMuted();
        return switch (style) {
            case FILLED -> onPrimary();
            case DANGER -> light() ? LIGHT_DANGER_TEXT : error();
            case TONAL -> onPrimaryContainer();
            case TEXT -> light() ? onPrimaryContainer() : primary();
        };
    }

    /** MD3 按钮：色调/填充/文字/危险四类，保留键盘焦点和禁用状态反馈。 */
    public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            float hover, boolean focused, boolean enabled, float opacity, ButtonStyle style) {
        button(g, x, y, w, h, h / 2, hover, focused, enabled, opacity, style);
    }

    /** 嵌入按钮组时沿用同一套状态色，圆角由外层布局指定。 */
    public static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius,
            float hover, boolean focused, boolean enabled, float opacity, ButtonStyle style) {
        int base = switch (style) {
            case FILLED -> primary();
            case TONAL -> primaryContainer();
            case DANGER -> errorContainer();
            case TEXT -> surface();
        };
        float state = enabled ? Math.clamp(hover, 0f, 1f) : 0f;
        float highlight = enabled && focused ? 0.12f : state * 0.08f;
        int foreground = buttonText(style, enabled);
        if (style == ButtonStyle.TEXT) {
            if (highlight > 0)
                RoundedRect.fill(g, x, y, w, h, radius, alpha(foreground, opacity * highlight));
        } else {
            int fill = enabled ? mix(base, foreground, highlight) : mix(palette().surface(), text(), 0.12f);
            float coverage = style == ButtonStyle.FILLED ? 1f : visualStyle().controlOpacity();
            RoundedRect.fill(g, x, y, w, h, radius, alpha(fill, opacity * coverage));
        }
        if (focused && enabled) {
            int focus = style == ButtonStyle.FILLED ? onPrimary()
                    : style == ButtonStyle.DANGER ? foreground : primary();
            RoundedRect.stroke(g, x + 1, y + 1, w - 2, h - 2, radius - 1, 1f, alpha(focus, opacity));
        }
    }

    /** 圆角输入容器，通过轻微状态层和描边反馈悬停/焦点，不绘制底部横线。 */
    public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean focused, boolean enabled, float opacity) {
        field(g, x, y, w, h, 0f, focused, enabled, opacity);
    }

    public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h,
            float hover, boolean focused, boolean enabled, float opacity) {
        float state = enabled ? Math.clamp(hover, 0f, 1f) : 0f;
        int radius = Math.min(6, h / 3);
        int fill = mix(palette().surfaceLow(), primary(), state * 0.05f);
        RoundedRect.fill(g, x, y, w, h, radius, alpha(fill, opacity * (enabled ? 0.9f : 0.5f)));
        boolean active = enabled && focused;
        int line = active ? primary() : mix(outline(), text(), state * 0.45f);
        RoundedRect.stroke(g, x, y, w, h, radius, active ? 1f : 0.55f,
                alpha(line, opacity * (active ? 1f : enabled ? 0.8f : 0.32f)));
    }

    /** 按行显示描述文字，超过可用行数时保留省略提示。 */
    @SuppressWarnings("null")
    public static void wrapped(GuiGraphicsExtractor g, Font font, Component text,
            int x, int y, int width, int maxLines, int color) {
        if (width <= 0 || maxLines <= 0)
            return;
        @SuppressWarnings("null")
        var lines = font.split(text, Math.max(1, width));
        int count = Math.min(maxLines, lines.size());
        for (int row = 0; row < count; row++) {
            var line = readableText(lines.get(row), color, textBackground());
            int lineY = y + row * (font.lineHeight + 2);
            if (row == count - 1 && lines.size() > count) {
                int ellipsisWidth = font.width("…");
                int end = x + Math.max(0, width - ellipsisWidth);
                g.enableScissor(x, lineY - 1, end, lineY + font.lineHeight + 1);
                g.text(font, line, x, lineY, color, false);
                g.disableScissor();
                if (ellipsisWidth <= width)
                    g.text(font, "…", Math.min(end, x + font.width(line)), lineY, color, false);
            } else {
                g.text(font, line, x, lineY, color, false);
            }
        }
    }

    /** 超长控件文字省略，不越过相邻按钮或输入框。 */
    @SuppressWarnings("null")
    public static void label(GuiGraphicsExtractor g, Font font, Component label,
            int x, int y, int width, int color, boolean centered) {
        int available = Math.max(0, width);
        if (available == 0)
            return;
        int background = (color & 0xFFFFFF) == (onPrimary() & 0xFFFFFF) ? primary()
                : (color & 0xFFFFFF) == (onPrimaryContainer() & 0xFFFFFF) ? primaryContainer() : palette().surface();
        var text = readableText(label.getVisualOrderText(), color, background);
        @SuppressWarnings("null")
        int textWidth = font.width(text);
        if (textWidth <= available) {
            g.text(font, text, centered ? x + (available - textWidth) / 2 : x, y, color, false);
            return;
        }
        int ellipsisWidth = font.width("…");
        if (available < ellipsisWidth)
            return;
        g.enableScissor(x, y - 1, x + available - ellipsisWidth, y + font.lineHeight + 1);
        g.text(font, text, x, y, color, false);
        g.disableScissor();
        g.text(font, "…", x + available - ellipsisWidth, y, color, false);
    }
}
