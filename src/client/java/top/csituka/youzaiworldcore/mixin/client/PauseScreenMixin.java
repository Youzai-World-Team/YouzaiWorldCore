package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.YzuiBackdrop;
import top.csituka.youzaiworldcore.client.screen.pause.YzuiPauseMenu;

/** 仅接管启用 YZUI 的完整暂停菜单。后台暂停提示保留原版生命周期和布局。 */
@Mixin(PauseScreen.class)
@SuppressWarnings("null")
public abstract class PauseScreenMixin extends Screen {

    @Unique
    private YzuiPauseMenu youzaiworldcore$pauseMenu;

    protected PauseScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void youzaiworldcore$restructurePauseButtons(CallbackInfo ci) {
        PauseScreen screen = (PauseScreen) (Object) this;
        String previousFocus = youzaiworldcore$pauseMenu == null ? null : youzaiworldcore$pauseMenu.focusedKey();
        youzaiworldcore$pauseMenu = ClientExternalSettings.usesNewLayout() && screen.showsPauseMenu()
                ? new YzuiPauseMenu(screen, previousFocus) : null;
    }

    /** 标题和玩家预览先于原版按钮绘制，原版音乐和退出提示继续参与渲染。 */
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void youzaiworldcore$renderPauseMenu(GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        if (youzaiworldcore$pauseMenu != null) youzaiworldcore$pauseMenu.render(g, mouseX, mouseY);
    }

    /** 沿用设置页的全屏遮罩与磨砂预设，保留原版延迟字幕。 */
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$renderPauseBackground(GuiGraphicsExtractor g, int mouseX, int mouseY,
            float partialTick, CallbackInfo ci) {
        if (youzaiworldcore$pauseMenu == null) return;
        YzuiBackdrop.render(g, this, partialTick);
        Minecraft.getInstance().gui.hud.extractDeferredSubtitles();
        ci.cancel();
    }

    /** 方向键按卡片位置导航，其余输入沿用原版 Screen。 */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (youzaiworldcore$pauseMenu != null && youzaiworldcore$pauseMenu.moveFocus(event)) return true;
        return super.keyPressed(event);
    }

    @Override
    protected void setInitialFocus() {
        if (youzaiworldcore$pauseMenu != null && youzaiworldcore$pauseMenu.restoreFocus()) return;
        super.setInitialFocus();
    }
}
