package top.csituka.youzaiworldcore.mixin.client;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.animation.YzuiScroll;

/** 在控件计算悬停和绘制子项前统一更新滚动位置。 */
@Mixin(AbstractWidget.class)
public abstract class ScrollFrameMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void youzaiworldcore$scrollFrame(CallbackInfo ci) {
        if ((Object) this instanceof YzuiScroll.Area area) area.youzaiworldcore$advanceScroll();
    }
}
