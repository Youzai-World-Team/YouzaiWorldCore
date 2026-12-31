package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiToast;

/** 配方提示与成就类型名称使用原版组件的双向排版结果。 */
@Mixin({AdvancementToast.class, RecipeToast.class})
public abstract class YzuiToastLabelMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
    private void youzaiworldcore$label(GuiGraphicsExtractor g, Font font, Component label,
            int x, int y, int color, boolean shadow, Operation<Void> original) {
        if (YzuiTheme.enabled()) YzuiToast.text(g, font, label.getVisualOrderText(), x, y, color);
        else original.call(g, font, label, x, y, color, shadow);
    }
}
