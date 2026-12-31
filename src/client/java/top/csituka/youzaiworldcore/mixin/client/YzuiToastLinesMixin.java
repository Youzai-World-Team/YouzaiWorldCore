package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.FriendToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiToast;

/** 系统通知在独立方法绘制各行，其余通知在提取方法直接提交已排版文字。 */
@Mixin({SystemToast.class, AdvancementToast.class, FriendToast.class, TutorialToast.class})
public abstract class YzuiToastLinesMixin {
    @WrapOperation(method = {"extractRenderState", "extractTextLines"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V"))
    private void youzaiworldcore$line(GuiGraphicsExtractor g, Font font, FormattedCharSequence line,
            int x, int y, int color, boolean shadow, Operation<Void> original) {
        if (YzuiTheme.enabled()) {
            // 系统通知没有左侧图标，缩短文字缩进，让两端留白接近。
            YzuiToast.text(g, font, line, (Object) this instanceof SystemToast ? 12 : x, y, color);
        } else original.call(g, font, line, x, y, color, shadow);
    }
}
