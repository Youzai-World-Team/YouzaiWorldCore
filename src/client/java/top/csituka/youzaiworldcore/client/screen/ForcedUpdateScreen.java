package top.csituka.youzaiworldcore.client.screen;

import net.minecraft.util.Util;
import java.net.URISyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.render.YzuiDialog;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiBackdrop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.client.update.ClientUpdateState;
import top.csituka.youzaiworldcore.update.UpdateResult;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;

/**
 * 强制更新弹窗——与 {@link QuitConfirmationScreen} 样式完全一致。
 * <p>检测到 forcedUpdate=true 时点击「加入服务器」后显示。
 * 玩家只能「前往下载」或「返回」，无法跳过。</p>
 */
@SuppressWarnings("null")
public class ForcedUpdateScreen extends Screen implements YzuiPopupScreen {

    private static final DebugLogger.ModuleLogger LOGGER = DebugLogger.CLIENT.module("ForcedUpdateScreen");

    private YzuiDialog dialog;
    private final Component body = Component.translatable("screen.youzaiworldcore.forced_update.message");

    private TransparentButton downloadBtn;
    private TransparentButton backBtn;

    // ============ 动画状态 ============

    public ForcedUpdateScreen() {
        super(Component.translatable("screen.youzaiworldcore.forced_update.title"));
    }

    @Override
    protected void init() {
        super.init();
        dialog = YzuiDialog.message(width, height, font, body);
        downloadBtn = addRenderableWidget(new TransparentButton(dialog.actionX(0), dialog.actionY(), dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.forced_update.download_btn"), this::onDownload));
        downloadBtn.setStyle(YzuiTheme.ButtonStyle.FILLED);
        backBtn = addRenderableWidget(new TransparentButton(dialog.actionX(1), dialog.actionY(), dialog.actionWidth(), YzuiDialog.ACTION_HEIGHT,
                Component.translatable("screen.youzaiworldcore.forced_update.back_btn"), this::onBack));
        backBtn.setStyle(YzuiTheme.ButtonStyle.TEXT);
        setFocused(backBtn);
    }

    // ============ 渲染 ============

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        dialog.draw(guiGraphics, font, getTitle(), body);
        super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
    }

    // ============ 输入事件 ============

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isActuallyClick) {
        if (GuiAnimationController.isExiting(this) || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        return super.mouseClicked(event, isActuallyClick);
    }

    @Override
    public boolean keyPressed(KeyEvent keyEvent) {
        if (GuiAnimationController.isExiting(this)) return true;
        if (keyEvent.key() == InputConstants.KEY_ESCAPE) { onBack(); return true; }
        return super.keyPressed(keyEvent);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        onBack();
    }

    // ========== 按钮回调 ==========

    private void onDownload() {
        if (GuiAnimationController.isExiting(this)) return;
        // 下载地址固定取自检查结果（系统默认下载页，不再支持自定义跳转地址）
        UpdateResult r = ClientUpdateState.get();
        String url = (r != null) ? r.downloadUrl() : null;
        if (url == null || url.isEmpty()) {
            LOGGER.warn("下载地址为空，无法打开下载页");
            return;
        }
        DebugLogger.CLIENT.debug("ForcedUpdateScreen", "显示下载页链接确认: {}", url);
        try {
            ConfirmLinkScreen.confirmLinkNow(this, Util.parseAndValidateUntrustedUri(url));
        } catch (URISyntaxException e) {
            LOGGER.warn("下载地址无效，已忽略：{}", url);
        }
    }

    private void onBack() {
        if (GuiAnimationController.isExiting(this)) return;
        startExitAnimation(() -> {
            Minecraft.getInstance().gui.setScreen(YzuiBackdrop.parent(this));
        });
    }

    private void startExitAnimation(Runnable onComplete) {
        if (!GuiAnimationController.isExiting(this)) onComplete.run();
    }

}
