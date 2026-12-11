package top.csituka.youzaiworldcore.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.KeyEvent;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.config.YzuiThemeMode;
import top.csituka.youzaiworldcore.client.config.YzuiVisualStyle;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiMenuPanel;
import top.csituka.youzaiworldcore.client.screen.widget.MenuCloseButton;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;

/** 界面外观设置与实时预览，所有选择仅保存在本机。 */
public final class YzuiAppearanceScreen extends Screen implements YzuiMenuScreen {
    private final Screen parent;
    private int panelX, panelY, panelWidth, panelHeight;

    public YzuiAppearanceScreen(Screen parent) {
        super(Component.translatable("screen.youzaiworldcore.appearance.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(440, width - 32);
        panelHeight = 284;
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        if (usesMenuOverlay())
            addRenderableWidget(new MenuCloseButton(panelX + panelWidth - 40, panelY + 8, this));
        int gap = 8, inner = panelWidth - 32;
        int themeWidth = (inner - gap) / 2;
        for (YzuiThemeMode mode : YzuiThemeMode.values()) {
            var button = new TransparentButton(panelX + 16 + mode.ordinal() * (themeWidth + gap),
                    panelY + 48, themeWidth, 26, text("theme." + mode.name().toLowerCase(java.util.Locale.ROOT)),
                    () -> {
                        ClientExternalSettings.setYzuiTheme(mode);
                        rebuildWidgets();
                    });
            button.setStyle(ClientExternalSettings.getYzuiTheme() == mode
                    ? YzuiTheme.ButtonStyle.FILLED
                    : YzuiTheme.ButtonStyle.TONAL);
            addRenderableWidget(button);
        }
        for (YzuiVisualStyle style : YzuiVisualStyle.values()) {
            var button = new TransparentButton(panelX + 16, panelY + 95 + style.ordinal() * 30,
                    inner, 25, text("style." + style.name().toLowerCase(java.util.Locale.ROOT)), () -> {
                        ClientExternalSettings.setYzuiVisualStyle(style);
                        rebuildWidgets();
                    });
            button.setStyle(ClientExternalSettings.getYzuiVisualStyle() == style
                    ? YzuiTheme.ButtonStyle.FILLED
                    : YzuiTheme.ButtonStyle.TONAL);
            addRenderableWidget(button);
        }
        addRenderableWidget(new TransparentButton(panelX + panelWidth - 96, panelY + panelHeight - 36,
                80, 24, Component.translatable("gui.done"), this::onClose));
    }

    @SuppressWarnings("null")
    @Override
    public void extractRenderState(@SuppressWarnings("null") GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        // 原版风格不铺面板，标题与选项直接浮在暗化后的世界上。
        if (!YzuiTheme.vanilla()) {
            if (usesMenuOverlay())
                YzuiMenuPanel.card(g, panelX, panelY, panelWidth, panelHeight);
            else
                YzuiTheme.card(g, panelX, panelY, panelWidth, panelHeight);
        }
        YzuiTheme.label(g, font, getTitle(), panelX + 16, panelY + 16, panelWidth - 68, YzuiTheme.pageText(), false);
        g.text(font, text("theme"), panelX + 16, panelY + 34, YzuiTheme.pageTextMuted(), false);
        g.text(font, text("effects"), panelX + 16, panelY + 81, YzuiTheme.pageTextMuted(), false);
        String selected = ClientExternalSettings.getYzuiVisualStyle().name().toLowerCase(java.util.Locale.ROOT);
        int descriptionY = panelY + 188;
        @SuppressWarnings("null")
        var lines = font.split(text("style." + selected + ".description"), panelWidth - 32);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.text(font, lines.get(i), panelX + 16, descriptionY + i * 11, YzuiTheme.pageTextMuted(), false);
        }
        // 原版风格没有主题色可图例，也不应再画出三个灰色方块。
        if (!YzuiTheme.vanilla()) {
            int[] colors = { YzuiTheme.primary(), YzuiTheme.primaryContainer(), YzuiTheme.secondaryContainer() };
            for (int i = 0; i < colors.length; i++) {
                RoundedRect.fill(g, panelX + 16 + i * 22, panelY + panelHeight - 33, 18, 18, 9, colors[i]);
            }
        }
        super.extractRenderState(g);
    }

    private static Component text(String suffix) {
        return Component.translatable("screen.youzaiworldcore.appearance." + suffix);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean usesMenuOverlay() {
        return Minecraft.getInstance().level != null;
    }

    @SuppressWarnings("null")
    @Override
    public boolean keyPressed(@SuppressWarnings("null") KeyEvent event) {
        return YzuiMenuScreen.handleEscape(this, event) || super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
