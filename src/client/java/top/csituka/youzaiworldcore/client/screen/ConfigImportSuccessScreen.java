package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.render.RoundedRect;

/**
 * 配置导入成功弹窗 — 不可 ESC 关闭，仅提供「关闭客户端」按钮强制重启。
 * <p>
 * 设计稿 §5.5：唯一关闭方式是点击按钮调用 {@link Minecraft#stop()}，确保配置立即生效。
 * </p>
 */
@SuppressWarnings("null")
public class ConfigImportSuccessScreen extends Screen implements YzuiPopupScreen {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("ConfigImportSuccessScreen");
    private static final String LOG_MODULE = "ConfigImportSuccessScreen";

    // ============ 布局常量 ============
    private static final int DIALOG_WIDTH = 400;
    private static final int DIALOG_HEIGHT = 208;
    @SuppressWarnings("unused")
    private static final int CORNER_RADIUS = 6;
    private static final int BUTTON_WIDTH = 120;
    private static final int BUTTON_HEIGHT = 24;

    private TransparentButton quitButton;

    public ConfigImportSuccessScreen() {
        super(Component.translatable("screen.youzaiworldcore.config_io.import_success_title"));
        LOGGER.debug("配置导入成功弹窗已打开");
    }

    @Override
    protected void init() {
        super.init();
        DebugLogger.CLIENT.debug(LOG_MODULE, "初始化配置导入成功弹窗");

        int dialogX = (this.width - DIALOG_WIDTH) / 2;
        int dialogY = (this.height - DIALOG_HEIGHT) / 2;

        int buttonX = dialogX + (DIALOG_WIDTH - BUTTON_WIDTH) / 2;
        int buttonY = dialogY + DIALOG_HEIGHT - BUTTON_HEIGHT - 20;

        this.quitButton = new TransparentButton(
                buttonX, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT,
                Component.translatable("screen.youzaiworldcore.config_io.import_success_quit"),
                this::onQuit);
        this.quitButton.setStyle(YzuiTheme.ButtonStyle.FILLED);
        addRenderableWidget(quitButton);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics) {
        int mouseX = guiGraphics.mouseX();
        int mouseY = guiGraphics.mouseY();
        float partialTick = guiGraphics.partialTicks();
        int x = (width - DIALOG_WIDTH) / 2, y = (height - DIALOG_HEIGHT) / 2;
        YzuiTheme.card(guiGraphics, x, y, DIALOG_WIDTH, DIALOG_HEIGHT);
        YzuiTheme.label(guiGraphics, font, title, x + 24, y + 24, DIALOG_WIDTH - 48, YzuiTheme.text(), false);
        YzuiTheme.wrapped(guiGraphics, font,
                Component.translatable("screen.youzaiworldcore.config_io.import_success_hint1"),
                x + 24, y + 58, DIALOG_WIDTH - 48, 3, YzuiTheme.textMuted());
        YzuiTheme.wrapped(guiGraphics, font,
                Component.translatable("screen.youzaiworldcore.config_io.import_success_hint2"),
                x + 24, y + 98, DIALOG_WIDTH - 48, 3, YzuiTheme.textMuted());
        super.extractRenderState(guiGraphics);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics) {
        int mouseX = guiGraphics.mouseX();
        int mouseY = guiGraphics.mouseY();
        float partialTick = guiGraphics.partialTicks();
        // 背景由共用屏幕入口在内容变换之前绘制，避免重复模糊与叠加遮罩。
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        double mx = event.x();
        double my = event.y();

        if (this.quitButton != null && isClicked(this.quitButton, mx, my)) {
            this.quitButton.onClick(event, isActuallyClick);
            return true;
        }
        return true; // 点击外部不穿透
    }

    @Override
    public boolean keyPressed(KeyEvent keyEvent) {
        return keyEvent.key() == InputConstants.KEY_ESCAPE || super.keyPressed(keyEvent);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // 不可 ESC 关闭
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ========== 回调 ==========

    private void onQuit() {
        DebugLogger.CLIENT.debug(LOG_MODULE, "用户确认关闭客户端，配置文件将在下次启动时生效");
        LOGGER.debug("用户确认关闭客户端");
        Minecraft.getInstance().stop();
    }

    private boolean isClicked(TransparentButton button, double mx, double my) {
        return mx >= button.getX() && mx < button.getX() + button.getWidth()
                && my >= button.getY() && my < button.getY() + button.getHeight();
    }

    @SuppressWarnings("unused")
    private void fillRoundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        // 圆角绘制统一走 RoundedRect（行扫描：r=6 时 135 次 fill -> 13 次）。
        // 原实现未做尺寸校验，r > min(w,h)/2 时会画出坐标反转/重叠的结果，此处会钳制半径。
        RoundedRect.fill(g, x, y, w, h, r, color);
    }
}
