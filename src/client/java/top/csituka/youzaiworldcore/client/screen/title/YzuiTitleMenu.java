package top.csituka.youzaiworldcore.client.screen.title;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import net.minecraft.util.Util;
import java.net.URISyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.ClientUpdateCheckerConfig;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.YzuiBrandLogo;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;
import top.csituka.youzaiworldcore.client.render.YzuiScrollbar;
import top.csituka.youzaiworldcore.client.screen.ForcedUpdateScreen;
import top.csituka.youzaiworldcore.client.screen.JoinBlockedScreen;
import top.csituka.youzaiworldcore.client.screen.QuitConfirmationScreen;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreTestScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.update.ClientUpdateState;
import top.csituka.youzaiworldcore.client.update.ClientAnnouncementState;
import top.csituka.youzaiworldcore.client.update.ClientAnnouncementState.Announcement;
import top.csituka.youzaiworldcore.mixin.client.ScreenAccessor;
import top.csituka.youzaiworldcore.update.TitleScreenScrollState;
import top.csituka.youzaiworldcore.update.UpdateChecker;
import top.csituka.youzaiworldcore.update.UpdateResult;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 标题页的主题卡片与操作入口；保留服务器限制、更新提示及原版选项路由。 */
@SuppressWarnings("null")
public final class YzuiTitleMenu {
    private static final YzuiScroll NEWS_SCROLL = new YzuiScroll();

    /** 标题页滚轮事件和公告绘制共享当前显示位置。 */
    public static void scrollNews(double vertical) {
        NEWS_SCROLL.by(-vertical * 16, TitleScreenScrollState.getMaxScroll());
        TitleScreenScrollState.setScrollOffset(NEWS_SCROLL.position());
    }

    private final YzuiScrollbar scrollbar = new YzuiScrollbar(YzuiScrollbar.Size.LIST);
    private final TitleScreen screen;
    private final Minecraft minecraft;
    private final Font font;
    private final TitleMenuLayout layout;
    private final List<TransparentButton> buttons = new ArrayList<>();
    private final TransparentButton downloadButton;
    private final TransparentButton ignoreButton;
    private UpdateResult displayedUpdate;
    private Announcement displayedAnnouncement;
    private List<FormattedCharSequence> bodyLines;

    public YzuiTitleMenu(TitleScreen screen) {
        this.screen = screen;
        ScreenAccessor accessor = (ScreenAccessor) screen;
        minecraft = accessor.youzaiworldcore$getMinecraft();
        font = accessor.youzaiworldcore$getFont();
        layout = TitleMenuLayout.of(screen.width, screen.height, ClientExternalSettings.isDevModeEnabled());
        accessor.youzaiworldcore$getChildren().clear();
        accessor.youzaiworldcore$getRenderables().clear();
        accessor.youzaiworldcore$getNarratables().clear();
        NEWS_SCROLL.jump(0);
        TitleScreenScrollState.reset();
        ClientAnnouncementState.refreshIfDue();

        addRow(layout.join(), "title.youzaiworldcore.join_server", this::join, MdiIcon.WORLD);
        addRow(layout.options(), "menu.options",
                () -> minecraft.gui.setScreen(new OptionsScreen(screen, minecraft.options)), MdiIcon.SETTINGS);
        addRow(layout.quit(), "menu.quit", () -> minecraft.gui.setScreen(new QuitConfirmationScreen()), MdiIcon.EXIT);
        if (layout.test().height() > 0)
            addRow(layout.test(), "title.youzaiworldcore.test_page", this::test, MdiIcon.BUILD);
        downloadButton = add(layout.download(false), "title.youzaiworldcore.update_download_btn",
                this::download, YzuiTheme.ButtonStyle.FILLED);
        ignoreButton = add(layout.ignore(), "title.youzaiworldcore.update_ignore_btn",
                this::ignore, YzuiTheme.ButtonStyle.TEXT);
        downloadButton.visible = ignoreButton.visible = false;
        DebugLogger.CLIENT.debug("YzuiTitleMenu", "标题页已初始化，尺寸 {}×{}，主题 {}", screen.width, screen.height, ClientExternalSettings.getYzuiTheme());
        if (ClientUpdateCheckerConfig.isCheckOnStartup()) {
            UpdateChecker.checkAsync(DebugLogger.CLIENT).thenAccept(result -> {
                if (result != null) ClientUpdateState.set(result);
            });
        }
    }

    private void addRow(TitleMenuLayout.Rect rect, String key, Runnable action, MdiIcon icon) {
        boolean first = rect == layout.join();
        boolean last = rect == (layout.test().height() > 0 ? layout.test() : layout.quit());
        var button = new TransparentButton(rect.x(), rect.y(), rect.width(), rect.height(),
                Component.translatable(key), action) {
            @Override
            protected void drawBackground(GuiGraphicsExtractor g, float hover, float opacity, YzuiTheme.ButtonStyle style) {
                YzuiListRow.draw(g, getX(), getY(), getWidth(), getHeight(), first, last, hover, isFocused(), opacity);
                YzuiRipple.draw(g, this, getX(), getY(), getWidth(), getHeight(), YzuiListRow.radius(first),
                        YzuiListRow.radius(last), YzuiTheme.text(), opacity);
            }
        };
        button.setTextInsets(YzuiListRow.PADDING, YzuiListRow.PADDING);
        button.setTextColor(YzuiTheme::text);
        button.setLeadingIcon(icon);
        register(button);
    }

    private TransparentButton add(TitleMenuLayout.Rect rect, String key, Runnable action, YzuiTheme.ButtonStyle style) {
        TransparentButton button = new TransparentButton(rect.x(), rect.y(), rect.width(), rect.height(),
                Component.translatable(key), action).setStyle(style);
        register(button);
        return button;
    }

    private void register(TransparentButton button) {
        button.setTooltip(Tooltip.create(button.getMessage()));
        ScreenAccessor accessor = (ScreenAccessor) screen;
        accessor.youzaiworldcore$getChildren().add(button);
        accessor.youzaiworldcore$getRenderables().add(button);
        accessor.youzaiworldcore$getNarratables().add(button);
        buttons.add(button);
    }

    /** 在原版全景之后、按钮之前绘制；透明度共用原版标题淡入值。 */
    public void render(GuiGraphicsExtractor g, float alpha, int mouseX, int mouseY) {
        for (TransparentButton button : buttons) button.setAlpha(alpha);
        if (alpha <= 0.01f) return;
        var logo = layout.logo();
        YzuiBrandLogo.render(g, YzuiBrandLogo.TEXTURE, logo.x(), logo.y(), logo.width(), alpha);
        renderSubtitle(g, alpha);
        var news = layout.news();
        YzuiTheme.card(g, news.x(), news.y(), news.width(), news.height(), alpha);
        renderNews(g, alpha, mouseX, mouseY);
    }

    private void renderNews(GuiGraphicsExtractor g, float alpha, int mouseX, int mouseY) {
        ClientAnnouncementState.refreshIfDue();
        UpdateResult update = visibleUpdate();
        Announcement announcement = update == null ? ClientAnnouncementState.get() : null;
        boolean forced = update != null && update.forcedUpdate();
        var body = layout.body(update != null, forced);
        if (bodyLines == null || displayedUpdate != update || !java.util.Objects.equals(displayedAnnouncement, announcement)) {
            displayedUpdate = update;
            displayedAnnouncement = announcement;
            bodyLines = wrapBody(update, announcement, body.width());
            NEWS_SCROLL.jump(0);
            TitleScreenScrollState.reset();
        }
        downloadButton.visible = update != null;
        ignoreButton.visible = update != null && !forced;
        downloadButton.active = update != null && update.downloadUrl() != null && !update.downloadUrl().isBlank();
        var download = layout.download(forced);
        downloadButton.setY(download.y());
        String heading = update == null ? "announcement_title" : forced ? "update_forced_title" : "update_title";
        label(g, announcement == null ? Component.translatable("title.youzaiworldcore." + heading)
                        : Component.literal(announcement.title()),
                new TitleMenuLayout.Rect(body.x(), layout.news().y() + layout.padding(), body.width() + 6, 10),
                forced ? YzuiTheme.error() : YzuiTheme.primary(), alpha);
        int lineHeight = font.lineHeight + 4;
        int contentHeight = Math.max(0, bodyLines.size() * lineHeight - 4);
        TitleScreenScrollState.setViewport(body.x(), body.y(), body.width() + 6, body.height(), contentHeight);
        TitleScreenScrollState.setScrollOffset(NEWS_SCROLL.sample(TitleScreenScrollState.getMaxScroll()));
        int offset = NEWS_SCROLL.pixels(1);
        g.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        try {
            for (int i = 0; i < bodyLines.size(); i++) {
                int y = body.y() + i * lineHeight - offset;
                if (y + font.lineHeight > body.y() && y < body.bottom()) {
                    g.text(font, bodyLines.get(i), body.x(), y, YzuiTheme.alpha(YzuiTheme.text(), alpha), false);
                }
            }
        } finally {
            g.disableScissor();
        }
        int max = TitleScreenScrollState.getMaxScroll();
        if (max > 0) {
            scrollbar.draw(g, body.x(), body.right() + 4.5f, body.y(), body.height(),
                    body.height(), contentHeight, offset, mouseX, mouseY, alpha);
        }
    }

    private List<FormattedCharSequence> wrapBody(UpdateResult update, Announcement announcement, int width) {
        List<Component> paragraphs = new ArrayList<>();
        if (update == null) {
            if (announcement != null) {
                if (!announcement.subtitle().isBlank()) paragraphs.add(Component.literal(announcement.subtitle()));
                for (String line : announcement.body()) paragraphs.add(Component.literal(line));
            } else {
                for (int i = 1; i <= 4; i++) paragraphs.add(Component.translatable("title.youzaiworldcore.announcement_line" + i));
            }
        } else {
            String type = update.latestType();
            paragraphs.add(Component.translatable("title.youzaiworldcore.update_latest",
                    update.latestVersion() + (type == null || type.isEmpty() ? "" : " (" + type + ")")));
            String date = update.releaseDate() == null ? "" : update.releaseDate();
            String time = update.releaseTime() == null ? "" : update.releaseTime();
            if (!date.isEmpty() || !time.isEmpty()) paragraphs.add(Component.translatable("title.youzaiworldcore.update_released", date, time));
            if (update.changelog() != null && !update.changelog().isEmpty()) {
                paragraphs.add(Component.translatable("title.youzaiworldcore.update_changelog"));
                for (String line : update.changelog()) paragraphs.add(Component.literal(line));
            }
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component paragraph : paragraphs) {
            List<FormattedCharSequence> wrapped = font.split(paragraph, width);
            if (wrapped.isEmpty()) lines.add(FormattedCharSequence.EMPTY);
            else lines.addAll(wrapped);
        }
        return List.copyOf(lines);
    }

    /** 公告和更新正文同时支持键盘翻页，按钮继续使用原版 Tab 焦点导航。 */
    public boolean keyPressed(int key) {
        int max = TitleScreenScrollState.getMaxScroll();
        if (max == 0) return false;
        double offset = TitleScreenScrollState.getScrollOffset();
        int page = Math.max(12, TitleScreenScrollState.getViewportHeight() - font.lineHeight);
        switch (key) {
            case InputConstants.KEY_PAGEUP -> offset -= page;
            case InputConstants.KEY_PAGEDOWN -> offset += page;
            case InputConstants.KEY_HOME -> offset = 0;
            case InputConstants.KEY_END -> offset = max;
            default -> { return false; }
        }
        TitleScreenScrollState.setScrollOffset(offset);
        NEWS_SCROLL.jump(TitleScreenScrollState.getScrollOffset());
        return true;
    }

    private static UpdateResult visibleUpdate() {
        if (!ClientUpdateCheckerConfig.isShowOnTitleScreen()) return null;
        UpdateResult result = ClientUpdateState.get();
        if (result == null || !result.updateAvailable()) return null;
        if (!result.forcedUpdate() && result.latestVersion() != null
                && result.latestVersion().equals(ClientExternalSettings.getIgnoredUpdateVersion())) return null;
        return result;
    }

    private void join() {
        UpdateResult update = visibleUpdate();
        if (update != null && update.forcedUpdate()) {
            minecraft.gui.setScreen(new ForcedUpdateScreen());
        } else if (JoinBlockedScreen.isBlocked()) {
            DebugLogger.CLIENT.debug("YzuiTitleMenu", "开发版账号命中限制，显示加入限制弹窗");
            minecraft.gui.setScreen(new JoinBlockedScreen());
        } else {
            connect("Youzai World", "play.mcyzw.top");
        }
    }

    private void test() {
        minecraft.gui.setScreen(new YouzaiWorldCoreTestScreen(screen, this::testEnvironment));
    }

    private void testEnvironment() {
        if ("dedicated".equals(ClientExternalSettings.getDebugModeType())) {
            connect("Debug Server", ClientExternalSettings.getDebugServerAddress());
        } else {
            minecraft.gui.setScreen(new SelectWorldScreen(screen));
        }
    }

    private void connect(String name, String address) {
        ConnectScreen.startConnecting(screen, minecraft, ServerAddress.parseString(address),
                new ServerData(name, address, ServerData.Type.OTHER), false, null);
    }

    private void download() {
        UpdateResult result = visibleUpdate();
        if (result == null || result.downloadUrl() == null || result.downloadUrl().isBlank()) return;
        DebugLogger.CLIENT.debug("YzuiTitleMenu", "显示更新下载链接确认");
        try {
            ConfirmLinkScreen.confirmLinkNow(screen, Util.parseAndValidateUntrustedUri(result.downloadUrl()));
        } catch (URISyntaxException e) {
            DebugLogger.CLIENT.warn("YzuiTitleMenu", "更新下载地址无效，已忽略：{}", result.downloadUrl());
        }
    }

    private void ignore() {
        UpdateResult result = visibleUpdate();
        if (result == null || result.forcedUpdate() || result.latestVersion() == null) return;
        ClientExternalSettings.setIgnoredUpdateVersion(result.latestVersion());
        DebugLogger.CLIENT.debug("YzuiTitleMenu", "已忽略版本更新提示: {}", result.latestVersion());
    }

    private void renderSubtitle(GuiGraphicsExtractor g, float alpha) {
        var rect = layout.subtitle();
        String text = font.plainSubstrByWidth(Component.translatable("title.youzaiworldcore.subtitle").getString(),
                Math.max(0, rect.width() - 2));
        panoramaLabel(g, font, text, rect.x() + 1, rect.y(), YzuiTheme.light() ? 0xFF1C3028 : 0xFFE3F0E7, alpha);
    }

    /** 标志下的副标题和左下角版本信息直接叠在全景上，使用与主题相反明度的外轮廓。 */
    public static void panoramaLabel(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, float alpha) {
        int outline = YzuiTheme.alpha(YzuiTheme.light() ? 0xFFFFFFFF : 0xFF101B17, alpha * 0.9f);
        YzuiTypography.outlined(g, font, text, x, y, YzuiTheme.alpha(color, alpha), outline);
    }

    private void label(GuiGraphicsExtractor g, Component text, TitleMenuLayout.Rect rect, int color, float alpha) {
        YzuiTheme.label(g, font, text, rect.x(), rect.y(), rect.width(), YzuiTheme.alpha(color, alpha), false);
    }
}
