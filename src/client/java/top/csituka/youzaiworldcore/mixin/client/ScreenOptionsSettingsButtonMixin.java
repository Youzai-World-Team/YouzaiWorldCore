package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.options.OptionsSettingsButtonPlacer;

/**
 * 每帧渲染前重新摆放「YouzaiWorldCore 设置…」按钮。
 * <p>
 * 原版何时排布、窗口缩放是否重跑 {@code init} 都不可靠，因此改为在渲染前按当前真实坐标
 * 重新摆放；放置逻辑幂等，只有检测到重叠时才下移，不会累积位移。
 */
@Mixin(Screen.class)
public class ScreenOptionsSettingsButtonMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"))
    private void youzaiworldcore$placeCoreSettingsButton(GuiGraphicsExtractor graphics,
            int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (ClientExternalSettings.isYzuiEnabled()) return;
        if (!((Object) this instanceof OptionsScreen screen)) return;
        OptionsSettingsButtonPlacer.place(screen);
    }
}
