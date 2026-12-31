package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.chat.ChatHudState;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 首次启动欢迎导览。
 * <p>
 * 导览依次展示欢迎页、界面与字体选择和完成页。选择只保存在本屏幕内，
 * 最后点击“关闭”时才写入 {@code yzwc/client/global_settings.json} 的
 * {@code core_module} 分节并返回打开导览前的屏幕。
 * </p>
 */
@SuppressWarnings("null")
public final class WelcomeGuideScreen extends Screen {

    private static final String MODULE = "WelcomeGuideScreen";
    private static final int PANEL_MAX_WIDTH = 480;
    private static final int PANEL_MAX_HEIGHT = 240;
    private static final int PANEL_MARGIN = 12;
    private static final int INSET = 12;
    private static final int CARD_GAP = 8;
    private static final int CARD_HEADER = 30;
    private static final int CARD_BOTTOM = 8;
    private static final int MIN_PREVIEW_HEIGHT = 32;
    private static final int BUTTON_WIDTH = 96;
    private static final int BUTTON_HEIGHT = 22;
    private static final int FONT_ROW_HEIGHT = 24;
    private static final int SUMMARY_HEIGHT = 46;

    private static int accentColor() {
        return YzuiTheme.primary();
    }

    private final Screen parentScreen;
    private final YzuiPageMotion<Pane> motion = new YzuiPageMotion<>();
    private Pane pane = new Pane(Page.WELCOME);

    private record Pane(Page page, List<PreviewOptionWidget> cards) {
        Pane(Page page) {
            this(page, new ArrayList<>(2));
        }
    }

    private boolean yzuiEnabled;
    private boolean oppoSansEnabled;
    private CheckboxButton fontToggle;

    private YzuiPageWindow pageWindow;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int pageTitleY;
    private int bodyY;
    private int bodyMaxLines;

    /**
     * @param parentScreen 打开导览前的屏幕，完成导览后原样返回
     */
    public WelcomeGuideScreen(Screen parentScreen) {
        super(Component.translatable("screen.youzaiworldcore.welcome_guide.title"));
        this.parentScreen = parentScreen;
        this.yzuiEnabled = ClientExternalSettings.isYzuiEnabled();
        this.oppoSansEnabled = ClientExternalSettings.isOppoSansEnabled();
        DebugLogger.CLIENT.entering(MODULE, "constructor",
                "yzui=" + yzuiEnabled);
    }

    @Override
    protected void init() {
        super.init();
        rebuildWidgets();
    }

    @Override
    protected void rebuildWidgets() {
        motion.finish();
        calculateLayout();
        showPane(new Pane(pane.page));
    }

    private int contentTop() {
        return panelY + 24;
    }

    private int navY() {
        return panelY + panelHeight - BUTTON_HEIGHT - 8;
    }

    private void showPane(Pane next) {
        clearFocus();
        clearWidgets();
        pane = next;
        int navY = navY();
        switch (pane.page) {
            case WELCOME -> addCenteredButton(navY,
                    Component.translatable("screen.youzaiworldcore.welcome_guide.start"),
                    () -> changePage(Page.YZUI));
            case YZUI -> {
                addChoiceCards();
                addWidget(fontToggle);
                addNavigationButtons(navY, Page.WELCOME, Page.COMPLETE);
            }
            case COMPLETE -> addCenteredButton(navY,
                    Component.translatable("screen.youzaiworldcore.welcome_guide.close"),
                    this::finishGuide);
        }
    }

    private void calculateLayout() {
        panelWidth = Math.max(1, Math.min(PANEL_MAX_WIDTH, width - PANEL_MARGIN * 2));
        panelHeight = Math.max(1, Math.min(PANEL_MAX_HEIGHT, height - PANEL_MARGIN * 2));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        pageWindow = YzuiPageWindow.around(panelX, panelWidth, width);
        pageTitleY = contentTop() + 4;
        bodyY = pageTitleY + 15;
        fontToggle = new CheckboxButton(panelX + INSET, navY() - FONT_ROW_HEIGHT - 6,
                panelWidth - INSET * 2, FONT_ROW_HEIGHT,
                Component.translatable("screen.youzaiworldcore.settings.oppo_sans"), oppoSansEnabled,
                () -> oppoSansEnabled = fontToggle.isChecked()).setWrapMessage(true);
        // 为两种字体固定预留正文空间，切换时卡片、滑块和开关都留在原位。
        int minCardHeight = CARD_HEADER + MIN_PREVIEW_HEIGHT + CARD_BOTTOM;
        bodyMaxLines = Math.clamp((fontToggle.getY() - bodyY - minCardHeight - 10) / 10, 1, 2);
    }

    private void addCenteredButton(int y, Component message, Runnable action) {
        TransparentButton button = new TransparentButton(
                panelX + (panelWidth - BUTTON_WIDTH) / 2, y,
                BUTTON_WIDTH, BUTTON_HEIGHT, message, action);
        button.setTextColor(0x000000);
        addRenderableWidget(button);
    }

    private void addNavigationButtons(int y, Page previous, Page next) {
        int centerX = panelX + panelWidth / 2;
        TransparentButton backButton = new TransparentButton(
                centerX - BUTTON_WIDTH - CARD_GAP / 2, y, BUTTON_WIDTH, BUTTON_HEIGHT,
                Component.translatable("screen.youzaiworldcore.welcome_guide.back"),
                () -> changePage(previous));
        backButton.setTextColor(0x000000);
        addRenderableWidget(backButton);

        TransparentButton nextButton = new TransparentButton(
                centerX + CARD_GAP / 2, y, BUTTON_WIDTH, BUTTON_HEIGHT,
                Component.translatable("screen.youzaiworldcore.welcome_guide.next"),
                () -> changePage(next));
        nextButton.setTextColor(0x000000);
        addRenderableWidget(nextButton);
    }

    private void addChoiceCards() {
        // 中途折返沿用离场卡片，预览滑块也从原位置返回。
        if (!pane.cards.isEmpty()) {
            pane.cards.forEach(this::registerCard);
            return;
        }
        int cardsTop = bodyY + bodyMaxLines * 10 + 6;
        int cardsHeight = Math.max(1, fontToggle.getY() - 4 - cardsTop);
        int cardWidth = (fontToggle.getWidth() - CARD_GAP) / 2;
        addPreviewCard(panelX + INSET, cardsTop, cardWidth, cardsHeight, false);
        addPreviewCard(panelX + INSET + cardWidth + CARD_GAP, cardsTop,
                cardWidth, cardsHeight, true);
    }

    private void addPreviewCard(int x, int y, int cardWidth, int cardHeight, boolean useYzuiStyle) {
        Component label = Component.translatable("screen.youzaiworldcore.welcome_guide." + (useYzuiStyle ? "yzui" : "vanilla_ui"));
        Runnable action = () -> selectYzui(useYzuiStyle);
        int innerX = x + 8;
        int innerWidth = Math.max(1, cardWidth - 16);
        int previewTop = y + CARD_HEADER;
        int previewHeight = cardHeight - CARD_HEADER - CARD_BOTTOM;
        int controlsX = innerX + Math.min(10, Math.max(2, innerWidth / 12));
        int controlsWidth = Math.max(1, innerWidth - (controlsX - innerX) * 2);
        int controlsGap = previewHeight >= 46 ? 8 : 3;
        int controlsHeight = Math.max(1, Math.min(20, (previewHeight - controlsGap - 8) / 2));
        int controlsTotalHeight = controlsHeight * 2 + controlsGap;
        int controlsY = previewTop + Math.max(1, (previewHeight - controlsTotalHeight) / 2);

        Button previewButton = Button.builder(
                Component.translatable("screen.youzaiworldcore.welcome_guide.preview_button"),
                button -> action.run())
                .bounds(controlsX, controlsY, controlsWidth, controlsHeight)
                .build();
        PreviewSlider previewSlider = new PreviewSlider(
                controlsX, controlsY + controlsHeight + controlsGap,
                controlsWidth, controlsHeight, action);

        if (!useYzuiStyle) {
            YzuiStyleOverride.set(previewButton, YzuiStyleOverride.STYLE_VANILLA_PREVIEW);
            YzuiStyleOverride.set(previewSlider, YzuiStyleOverride.STYLE_VANILLA_PREVIEW);
        }

        var card = new PreviewOptionWidget(x, y, cardWidth, cardHeight, label, useYzuiStyle, action,
                previewButton, previewSlider);
        pane.cards.add(card);
        registerCard(card);
    }

    private void registerCard(PreviewOptionWidget card) {
        // 子控件先接收输入。卡片和子控件都由正文绘制，底部导航仍由原版屏幕独立绘制。
        if (card.hasPreview()) {
            addWidget(card.previewButton);
            addWidget(card.previewSlider);
        }
        addWidget(card);
    }

    private void selectYzui(boolean enabled) {
        DebugLogger.CLIENT.stateChange(MODULE, "guide_selection", "yzui_enabled", yzuiEnabled, enabled);
        yzuiEnabled = enabled;
    }

    private void changePage(Page target) {
        Pane previous = pane;
        DebugLogger.CLIENT.stateChange(MODULE, "guide", "page", previous.page, target);
        long now = System.nanoTime();
        Pane leaving = motion.sample(now);
        showPane(leaving != null && leaving.page == target ? leaving : new Pane(target));
        motion.start(previous.page.index, target.index, pageWindow.travel(), navY() - contentTop(), previous, now);
    }

    private void finishGuide() {
        DebugLogger.CLIENT.entering(MODULE, "finishGuide",
                "yzui=" + yzuiEnabled);
        boolean fontChanged = oppoSansEnabled != ClientExternalSettings.isOppoSansEnabled();
        ClientExternalSettings.completeWelcomeGuide(yzuiEnabled, oppoSansEnabled);
        if (fontChanged) ChatHudState.refresh();
        Minecraft client = Minecraft.getInstance();
        client.gui.setScreen(parentScreen);
        DebugLogger.CLIENT.exiting(MODULE, "finishGuide");
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        YzuiTypography.previewFont(oppoSansEnabled, () -> drawGuide(graphics, mouseX, mouseY, partialTick));
    }

    private void drawGuide(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawCentered(graphics, title, panelY + 8, YzuiTheme.text());
        Component progress = Component.translatable(
                "screen.youzaiworldcore.welcome_guide.progress", pane.page.index, Page.values().length);
        graphics.text(font, progress,
                panelX + panelWidth - INSET - font.width(progress), panelY + 8,
                YzuiTheme.textMuted(), false);

        Pane leaving = motion.sample(System.nanoTime());
        if (leaving == null) {
            drawPane(graphics, pane, false, mouseX, mouseY, partialTick);
        } else {
            pageWindow.clip(graphics, contentTop(), navY());
            try {
                pageWindow.draw(graphics, () -> {
                    drawPane(graphics, leaving, true, -1, -1, partialTick);
                    drawPane(graphics, pane, false, -1, -1, partialTick);
                });
            } finally {
                graphics.disableScissor();
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void drawPane(GuiGraphicsExtractor graphics, Pane content, boolean departing,
            int mouseX, int mouseY, float partialTick) {
        Page page = content.page;
        int top = contentTop();
        int textWidth = panelWidth - 2 * INSET;
        if (page != Page.YZUI) {
            int bodyLines = Math.min(3, font.split(page.body(), textWidth).size());
            int textHeight = 16 + bodyLines * 10;
            int groupHeight = textHeight + (page == Page.COMPLETE ? 10 + SUMMARY_HEIGHT : 0);
            int titleY = top + Math.max(0, (navY() - top - groupHeight) / 2);
            motion.draw(graphics, departing, 0, () -> {
                drawCentered(graphics, page.title(), titleY, YzuiTheme.text());
                drawCenteredWrapped(graphics, page.body(), titleY + 16, textWidth, 3, YzuiTheme.textMuted());
            });
            if (page == Page.COMPLETE) {
                int summaryY = titleY + textHeight + 10;
                motion.draw(graphics, departing, summaryY - top, () -> drawCompleteContent(graphics, summaryY));
            }
            return;
        }
        motion.draw(graphics, departing, pageTitleY - top, () -> drawCentered(graphics, page.title(), pageTitleY, YzuiTheme.text()));
        motion.draw(graphics, departing, bodyY - top, () -> drawCenteredWrapped(graphics, page.body(), bodyY,
                textWidth, bodyMaxLines, YzuiTheme.textMuted()));
        for (PreviewOptionWidget card : content.cards)
            motion.draw(graphics, departing, card.getY() - top,
                    () -> card.extractRenderState(graphics, mouseX, mouseY, partialTick));
        motion.draw(graphics, departing, fontToggle.getY() - top,
                () -> fontToggle.extractRenderState(graphics, mouseX, mouseY, partialTick));
    }

    private void drawCompleteContent(GuiGraphicsExtractor graphics, int y) {
        int summaryWidth = Math.min(240, panelWidth - 2 * INSET);
        int x = panelX + (panelWidth - summaryWidth) / 2;
        RoundedRect.fill(graphics, x, y, summaryWidth, SUMMARY_HEIGHT, 6, YzuiTheme.surfaceHigh());
        graphics.text(font, Component.translatable("screen.youzaiworldcore.welcome_guide.summary_yzui",
                settingState(yzuiEnabled)), x + INSET, y + 10, YzuiTheme.text(), false);
        graphics.text(font, Component.translatable("screen.youzaiworldcore.welcome_guide.summary_font",
                settingState(oppoSansEnabled)), x + INSET, y + 27, YzuiTheme.text(), false);
    }

    private Component settingState(boolean enabled) {
        String suffix = enabled ? "enabled" : "disabled";
        return Component.translatable("screen.youzaiworldcore.welcome_guide." + suffix)
                .withStyle(style -> style.withColor(enabled ? YzuiTheme.success() : YzuiTheme.textMuted()));
    }

    private void drawCentered(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        graphics.text(font, text, (width - font.width(text)) / 2, y, color, false);
    }

    private void drawCenteredWrapped(GuiGraphicsExtractor graphics, Component text,
            int y, int maxWidth, int maxLines, int color) {
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        int count = Math.min(maxLines, lines.size());
        for (int i = 0; i < count; i++) {
            FormattedCharSequence line = lines.get(i);
            graphics.text(font, line, (width - font.width(line)) / 2, y + i * 10, color, false);
        }
    }

    private void renderPreviewCard(GuiGraphicsExtractor graphics, PreviewOptionWidget widget,
            int mouseX, int mouseY, float partialTick) {
        boolean selected = widget.yzui == yzuiEnabled;
        boolean highlighted = widget.isHoveredOrFocused() || widget.previewButton.isHoveredOrFocused()
                || widget.previewSlider.isHoveredOrFocused();
        int border = selected || highlighted ? accentColor() : YzuiTheme.outlineVariant();
        int fill = selected ? YzuiTheme.primaryContainer() : YzuiTheme.surfaceLow();
        RoundedRect.fillWithBorder(graphics, widget.getX(), widget.getY(),
                widget.getWidth(), widget.getHeight(), 7, 6, border, fill);
        YzuiRipple.draw(graphics, widget, widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(),
                7, 7, YzuiTheme.text(), widget.getAlpha());

        int innerX = widget.getX() + 8;
        int innerWidth = widget.getWidth() - 16;
        List<FormattedCharSequence> labelLines = font.split(widget.getMessage(), innerWidth);
        int labelCount = Math.min(2, labelLines.size());
        int labelColor = selected ? YzuiTheme.onPrimaryContainer() : YzuiTheme.text();
        int labelHeight = widget.hasPreview() ? CARD_HEADER : widget.getHeight();
        int labelTop = widget.getY() + (labelHeight - labelCount * 10) / 2;
        for (int i = 0; i < labelCount; i++) {
            FormattedCharSequence line = labelLines.get(i);
            graphics.text(font, line,
                    widget.getX() + (widget.getWidth() - font.width(line)) / 2,
                    labelTop + i * 10, labelColor, false);
        }

        if (!widget.hasPreview()) return;
        int previewTop = widget.getY() + CARD_HEADER;
        int previewBottom = widget.getBottom() - CARD_BOTTOM;

        RoundedRect.fill(graphics, innerX, previewTop, innerWidth, previewBottom - previewTop, 5, YzuiTheme.surfaceHigh());
        widget.previewButton.extractRenderState(graphics, mouseX, mouseY, partialTick);
        widget.previewSlider.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // 背景由共用屏幕入口在内容变换之前绘制，避免重复模糊与叠加遮罩。
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.y() >= contentTop() && event.y() < navY())
            motion.finish();
        Pane before = pane;
        boolean handled = super.mouseClicked(event, doubleClick);
        // 原版在按钮回调返回后才交付焦点，换页后不能再聚焦刚被移除的导航按钮。
        if (pane != before) {
            clearFocus();
            setDragging(false);
        }
        return handled;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_ESCAPE) {
            return true;
        }
        if (event.key() == InputConstants.KEY_TAB || !(getFocused() instanceof TransparentButton))
            motion.finish();
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private enum Page {
        WELCOME(1, "welcome_title", "welcome_body"),
        YZUI(2, "yzui_title", "yzui_body"),
        COMPLETE(3, "complete_title", "complete_body");

        private final int index;
        private final String titleKey;
        private final String bodyKey;

        Page(int index, String titleKey, String bodyKey) {
            this.index = index;
            this.titleKey = "screen.youzaiworldcore.welcome_guide." + titleKey;
            this.bodyKey = "screen.youzaiworldcore.welcome_guide." + bodyKey;
        }

        private Component title() {
            return Component.translatable(titleKey);
        }

        private Component body() {
            return Component.translatable(bodyKey);
        }
    }

    private final class PreviewOptionWidget extends AbstractButton {

        private final boolean yzui;
        private final Runnable onPress;
        private final Button previewButton;
        private final PreviewSlider previewSlider;

        private PreviewOptionWidget(int x, int y, int width, int height, Component message,
                boolean yzui, Runnable onPress,
                Button previewButton, PreviewSlider previewSlider) {
            super(x, y, width, height, message);
            this.yzui = yzui;
            this.onPress = onPress;
            this.previewButton = previewButton;
            this.previewSlider = previewSlider;
        }

        private boolean hasPreview() {
            return getHeight() >= CARD_HEADER + MIN_PREVIEW_HEIGHT + CARD_BOTTOM;
        }

        @Override
        protected void extractContents(
                GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            renderPreviewCard(graphics, this, mouseX, mouseY, partialTick);
        }

        @Override
        public void onPress(InputWithModifiers input) {
            onPress.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            this.defaultButtonNarrationText(narrationElementOutput);
        }
    }

    /** 共用滑块交互，原版示例卡单独保留原生滑块外观。 */
    private final class PreviewSlider extends AbstractSliderButton {

        private final Runnable onChange;

        private PreviewSlider(int x, int y, int width, int height,
                Runnable onChange) {
            super(x, y, width, height, Component.empty(), 0.5D);
            this.onChange = onChange;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(Math.round(value * 100.0D) + "%"));
        }

        @Override
        protected void applyValue() {
            onChange.run();
        }

    }
}
