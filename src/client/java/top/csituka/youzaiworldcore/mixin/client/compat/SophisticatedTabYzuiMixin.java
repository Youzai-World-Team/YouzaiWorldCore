package top.csituka.youzaiworldcore.mixin.client.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiSophisticatedStyle;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 不固定展开尺寸；兼容 ICraftingUIPart 与 Crafting Tweaks 占用的附加宽度。 */
@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.Tab", remap = false)
public abstract class SophisticatedTabYzuiMixin {
    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true, require = 0)
    private void youzaiworldcore$tab(GuiGraphicsExtractor g, Minecraft client, int mouseX, int mouseY,
            CallbackInfo ci) {
        if (!YzuiSophisticatedStyle.active() || !((Object) this instanceof SophisticatedWidgetAccessor w)) return;
        int x = w.youzaiworldcore$x(), y = w.youzaiworldcore$y();
        int width = w.youzaiworldcore$width(), height = w.youzaiworldcore$height();
        if (width <= 0 || height <= 0) return;
        YzuiSophisticatedStyle.area(g, x, y, width, height);
        RoundedRect.fill(g, x, y + 4, 2, Math.max(0, Math.min(16, height - 8)), 1, YzuiTheme.primary());
        ci.cancel();
    }
}
