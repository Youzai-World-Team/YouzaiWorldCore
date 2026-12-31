package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;

/** 只统一色块边缘；颜色预览、透明棋盘和颜色 setter 继续由模组负责。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ColorButton", remap = false)
public abstract class SophisticatedColorButtonYzuiMixin {
    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true, require = 0)
    private void youzaiworldcore$colorButton(GuiGraphicsExtractor g, Minecraft client, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || !((Object) this instanceof SophisticatedWidgetAccessor w)) return;
        int x = w.youzaiworldcore$x(), y = w.youzaiworldcore$y();
        int width = w.youzaiworldcore$width(), height = w.youzaiworldcore$height();
        boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        // 原色块填充是直角，边缘也用直角，避免色块露出圆角底板。
        g.fill(x, y, x + width, y + height,
                hovered || w.youzaiworldcore$focused() ? YzuiTheme.primary() : YzuiTheme.outline());
        YzuiRipple.draw(g, this, x, y, width, height, 0, 0, YzuiTheme.text(), 1f);
        ci.cancel();
    }
}
