package top.csituka.youzaiworldcore.client.hud;

import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.YzHudComponent;
import top.csituka.youzaiworldcore.client.config.YzHudSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * YZUI 原版侧边栏记分板渲染器。
 *
 * <p>只替换记分板的视觉表现，目标选择、隐藏条目过滤、队伍名称格式和数字格式
 * 均沿用原版逻辑。面板采用 YZUI 半透明白色圆角容器，标题和每条记分板项目使用
 * 独立的圆角行背景，以便在不同世界背景上保持可读性。</p>
 *
 * <p>是否启用由 {@link #isYzuiStyleEnabled()} 决定：只有「使用 YZUI」开启才采用本渲染器，
 * 关闭后回退到原版记分板与原版固定位置。</p>
 */
@SuppressWarnings("null")
public final class ScoreboardSidebarRenderer {

    private static final String MODULE = "ScoreboardSidebarRenderer";

    private static final int MAX_ENTRIES = 15;
    private static final int SCREEN_MARGIN = 4;
    private static final int PADDING = YzHudLayout.PADDING;
    private static final int HEADER_GAP = 2;
    private static final int ROW_TEXT_INSET = 6;
    private static final int COLUMN_GAP = 7;

    private static int textColor() { return YzuiTheme.text(); }

    private static String lastObjectiveName;
    private static int lastEntryCount = -1;
    private static int previewWidth = 180;
    private static int previewRowHeight = 16;
    private static int previewHeight = PADDING * 2 + HEADER_GAP + (MAX_ENTRIES + 1) * previewRowHeight;

    public static int previewWidth() { return previewWidth; }
    public static int previewHeight() { return previewHeight; }


    private ScoreboardSidebarRenderer() {
    }

    /** 注册客户端记分板渲染器，并记录初始化里程碑。 */
    public static void initialize() {
        DebugLogger.CLIENT.debug(MODULE, "YZUI 记分板侧边栏渲染器已初始化");
    }

    /**
     * 判断记分板侧边栏当前是否使用 YZUI 样式。
     *
     * <p>只有「使用 YZUI」开启时才接管记分板：面板样式、位置与透明度由 YZHUD
     * 设置控制。关闭 YZUI 后保留原版记分板与原版固定位置，不再读取 YZHUD 的
     * 记分板组件设置，避免与资源包替换的原版 HUD 冲突。</p>
     *
     * @return YZUI 记分板样式生效时返回 {@code true}
     */
    public static boolean isYzuiStyleEnabled() {
        return ClientExternalSettings.usesNewLayout();
    }

    /**
     * 绘制一个记分板目标。
     *
     * @param graphics 当前 HUD 图形提取器
     * @param objective 当前侧边栏显示目标
     */
    public static void render(GuiGraphicsExtractor graphics, Objective objective) {
        if (objective == null || !YzHudSettings.isEnabled(YzHudComponent.SCOREBOARD)
                || YzHudSettings.getOpacity(YzHudComponent.SCOREBOARD) <= 0.0F) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        Scoreboard scoreboard = objective.getScoreboard();
        NumberFormat numberFormat = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);

        List<DisplayEntry> entries = collectEntries(scoreboard, objective, numberFormat);
        // 小窗口先收紧行距，保留能完整显示的条目；预览沿用实际行高。
        int availableHeight = graphics.guiHeight() - SCREEN_MARGIN * 2;
        int rowHeight = Math.clamp((availableHeight - 2 * PADDING - HEADER_GAP) / (entries.size() + 1),
                font.lineHeight + 4, font.lineHeight + 7);
        int headerHeight = rowHeight;
        int minimumPanelHeight = PADDING * 2 + headerHeight + HEADER_GAP;
        int maxVisibleRows = Math.max(0,
                (availableHeight - minimumPanelHeight) / rowHeight);
        if (entries.size() > maxVisibleRows) {
            entries = new ArrayList<>(entries.subList(0, maxVisibleRows));
        }

        int titleWidth = font.width(objective.getDisplayName());
        int maxNameWidth = 0;
        int maxScoreWidth = 0;
        for (DisplayEntry entry : entries) {
            maxNameWidth = Math.max(maxNameWidth, font.width(entry.name()));
            maxScoreWidth = Math.max(maxScoreWidth, font.width(entry.score()));
        }

        int scoreSeparatorWidth = maxScoreWidth > 0 ? font.width(":") + COLUMN_GAP : 0;
        int desiredContentWidth = Math.max(titleWidth + 2 * ROW_TEXT_INSET,
                maxNameWidth + scoreSeparatorWidth + maxScoreWidth + ROW_TEXT_INSET * 2);
        int maxContentWidth = Math.max(1,
                graphics.guiWidth() - SCREEN_MARGIN * 2 - PADDING * 2);
        int contentWidth = Math.max(1, Math.min(desiredContentWidth, maxContentWidth));
        int panelWidth = contentWidth + PADDING * 2;
        int panelHeight = minimumPanelHeight + entries.size() * rowHeight;
        previewWidth = panelWidth;
        previewHeight = panelHeight;
        previewRowHeight = rowHeight;
        float componentScale = YzHudSettings.getScale(YzHudComponent.SCOREBOARD);
        int scaledWidth = Math.max(1, Math.round(panelWidth * componentScale));
        int scaledHeight = Math.max(1, Math.round(panelHeight * componentScale));
        int panelX = YzHudLayout.componentLeft(YzHudComponent.SCOREBOARD, graphics.guiWidth(), scaledWidth);
        int panelTop = YzHudLayout.componentTop(YzHudComponent.SCOREBOARD, graphics.guiHeight(), scaledHeight);

        YzHudSettings.beginRender(YzHudComponent.SCOREBOARD);
        graphics.pose().pushMatrix();
        graphics.pose().translate(panelX * (1.0F - componentScale),
                panelTop * (1.0F - componentScale));
        graphics.pose().scale(componentScale, componentScale);
        try {

        int rowTextWidth = Math.max(1, contentWidth - ROW_TEXT_INSET * 2);
        int scoreColumnWidth = Math.min(maxScoreWidth,
                Math.max(0, (rowTextWidth - (maxScoreWidth > 0 ? COLUMN_GAP : 0)) / 3));
        int nameColumnWidth = maxScoreWidth > 0
                ? Math.max(1, rowTextWidth - COLUMN_GAP - scoreColumnWidth)
                : rowTextWidth;

        background(graphics, panelX, panelTop, panelWidth, panelHeight, rowHeight, entries.size(), YzHudSettings.getOpacity());

        FormattedCharSequence clippedTitle = clip(objective.getDisplayName(), font, rowTextWidth);
        int titleX = panelX + (panelWidth - font.width(clippedTitle)) / 2;
        int titleY = panelTop + PADDING + (headerHeight - font.lineHeight) / 2;
        YzuiTheme.hudText(graphics, font, clippedTitle, titleX, titleY, textColor(), YzHudSettings.getOpacity());

        int rowX = panelX + PADDING;
        int rowWidth = Math.max(1, panelWidth - PADDING * 2);
        int rowStartY = panelTop + PADDING + headerHeight + HEADER_GAP;
        int textColor = textColor();

        for (int index = 0; index < entries.size(); index++) {
            DisplayEntry entry = entries.get(index);
            int rowY = rowStartY + index * rowHeight;
            int textY = rowY + Math.max(0, (rowHeight - font.lineHeight) / 2);
            FormattedCharSequence name = clip(entry.name(), font, nameColumnWidth);
            YzuiTheme.hudText(graphics, font, name, rowX + ROW_TEXT_INSET, textY, textColor, YzHudSettings.getOpacity());

            if (scoreColumnWidth > 0 && !entry.score().getString().isEmpty()) {
                FormattedCharSequence score = clip(entry.score(), font, scoreColumnWidth);
                int scoreX = rowX + rowWidth - ROW_TEXT_INSET - font.width(score);
                YzuiTheme.hudText(graphics, font, score, scoreX, textY, textColor, YzHudSettings.getOpacity());
            }
        }

        if (!objective.getName().equals(lastObjectiveName) || entries.size() != lastEntryCount) {
            if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
                DebugLogger.CLIENT.trace(MODULE, "记分板目标={}，显示条目={}，面板={}x{}", objective.getName(), entries.size(), panelWidth, panelHeight);
            }
            lastObjectiveName = objective.getName();
            lastEntryCount = entries.size();
        }
        } finally {
            graphics.pose().popMatrix();
            YzHudSettings.endRender();
        }
    }

    /** 使用最近一次真实记分板的尺寸和相同分组间距预览。 */
    public static void preview(GuiGraphicsExtractor g, Font font, float opacity) {
        int rowHeight = previewRowHeight;
        int count = Math.max(0, (previewHeight - PADDING * 2 - HEADER_GAP) / rowHeight - 1);
        background(g, 0, 0, previewWidth, previewHeight, rowHeight, count, opacity);
        int ink = YzuiTheme.alpha(YzuiTheme.textMuted(), .35f * opacity);
        RoundedRect.pill(g, previewWidth * .3f, PADDING + rowHeight / 2 - 1, previewWidth * .4f, 3, ink);
        for (int i = 0; i < count; i++) {
            int cy = PADDING + rowHeight + HEADER_GAP + i * rowHeight + rowHeight / 2;
            RoundedRect.pill(g, PADDING + ROW_TEXT_INSET, cy - 1, previewWidth * .45f, 2, ink);
            RoundedRect.pill(g, previewWidth - PADDING - ROW_TEXT_INSET - 10, cy - 1, 10, 2, ink);
        }
    }

    private static void background(GuiGraphicsExtractor g, int x, int y, int w, int h,
            int rowHeight, int rows, float opacity) {
        YzuiTheme.hudTextCard(g, x, y, w, h, opacity);
        int top = y + PADDING;
        RoundedRect.panel(g, x + PADDING, top, w - 2 * PADDING, rowHeight, 7, rows == 0 ? 7 : 2, 0,
                YzuiTheme.multiplyAlpha(YzuiTheme.hudSelected(), opacity));
        for (int i = 0; i < rows; i++) {
            YzuiTheme.hudListRow(g, x + PADDING, top + rowHeight + HEADER_GAP + i * rowHeight,
                    w - 2 * PADDING, rowHeight - 1, false, i == rows - 1, opacity);
        }
    }

    private static List<DisplayEntry> collectEntries(
            Scoreboard scoreboard, Objective objective, NumberFormat numberFormat) {
        List<DisplayEntry> entries = new ArrayList<>();
        scoreboard.listPlayerScores(objective).stream()
                .filter(entry -> !entry.isHidden())
                .sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()
                        .thenComparing(PlayerScoreEntry::owner,
                                String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_ENTRIES)
                .forEach(entry -> {
                    PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
                    Component name = PlayerTeam.formatNameForTeam(team, entry.ownerName());
                    Component score = entry.formatValue(numberFormat);
                    entries.add(new DisplayEntry(name, score));
                });
        return entries;
    }

    /** 按最大宽度截断文字并保留原有队伍颜色、前缀与数字格式。 */
    private static FormattedCharSequence clip(FormattedText text, Font font, int maxWidth) {
        return YzuiTheme.readableText(Language.getInstance().getVisualOrder(
                font.substrByWidth(text, Math.max(0, maxWidth))), textColor(), YzuiTheme.palette().surfaceHigh());
    }

    private record DisplayEntry(Component name, Component score) {
    }
}
