package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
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

    private YzuiDialog dialog;
    private final Component body = Component.translatable("screen.youzaiworldcore.config_io.import_success_hint1")
            .append("\n\n").append(Component.translatable("screen.youzaiworldcore.config_io.import_success_hint2"));

    private TransparentButton quitButton;

    public ConfigImportSuccessScreen() {
        super(Component.translatable("screen.youzaiworldcore.config_io.import_success_title"));
        LOGGER.debug("配置导入成功弹窗已打开");
    }

    @Override
    protected void init() {
        super.init();
        DebugLogger.CLIENT.debug(LOG_MODULE, "初始化配置导入成功弹窗");

        dialog = YzuiDialog.message(width, height, font, body);

        this.quitButton = new TransparentButton(
                dialog.actionX(0), dialog.actionY(), dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.config_io.import_success_quit"),
                this::onQuit);
        this.quitButton.setStyle(YzuiTheme.ButtonStyle.FILLED);
        addRenderableWidget(quitButton);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        dialog.draw(guiGraphics, font, getTitle(), body);
        super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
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
