package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiRecipeBook;
import top.csituka.youzaiworldcore.client.render.YzuiViewport;
import top.csituka.youzaiworldcore.client.animation.YzuiHover;
import top.csituka.youzaiworldcore.client.render.YzuiControls;

/** 两种 YZUI 布局的布尔配方过滤器沿用统一开关，设置页由具名控件接管。 */
@Mixin(CycleButton.class)
public class CycleButtonYzuiMixin {
    @Unique private YzuiHover youzaiworldcore$progress;

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$cycleButton(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (!youzaiworldcore$shouldApplyYzui()) return;
        CycleButton<?> self = (CycleButton<?>) (Object) this;
        if (!(self.getValue() instanceof Boolean selected)) return;
        int x = self.getX(), y = self.getY(), w = self.getWidth(), h = self.getHeight();
        if (youzaiworldcore$progress == null)
            youzaiworldcore$progress = new YzuiHover();
        YzuiControls.toggle(g, x + w * 0.5f, y + h * 0.5f, w, h, youzaiworldcore$progress.sample(selected),
                self.active && self.isMouseOver(mx, my), self.active && self.isFocused(),
                self.getAlpha() * (self.active ? 1f : YzuiControls.DISABLED_OPACITY));
        ci.cancel();
    }

    @Unique
    private static boolean youzaiworldcore$shouldApplyYzui() {
        Screen screen = YzuiViewport.renderingScreen();
        // 原版布局没有自定义视口，配方书仍使用同一套按钮。
        if (screen == null) screen = Minecraft.getInstance().gui.screen();
        // 设置页的布尔选项必须显示名称和值，交给通用 MD3 按钮绘制文字。
        if (screen instanceof top.csituka.youzaiworldcore.client.screen.options.YzuiOptionsScreen
                || screen instanceof top.csituka.youzaiworldcore.client.screen.options.YzuiGameRulesScreen) return false;
        return screen instanceof AbstractRecipeBookScreen<?> ? YzuiRecipeBook.styleButtons() : YzuiTheme.isModScreen(screen);
    }
}
