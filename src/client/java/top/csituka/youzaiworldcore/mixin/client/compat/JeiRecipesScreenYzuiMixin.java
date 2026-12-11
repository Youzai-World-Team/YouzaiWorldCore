package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 配方窗口绘制作用域；嵌套预览结束后恢复上一层主题状态。 */
@Mixin(value = RecipesGui.class, remap = false)
public abstract class JeiRecipesScreenYzuiMixin {
    @WrapMethod(method = "extractRenderState")
    private void youzaiworldcore$content(GuiGraphicsExtractor g,
            Operation<Void> original) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float delta = g.partialTicks();
        // 世界卸载后不继续让配方/提示插件访问旧玩家或注册表。
        if (!YzuiJeiStyle.inGame()) return;
        boolean previous = YzuiJeiStyle.beginContent();
        try {
            original.call(g, mouseX, mouseY, delta);
        } finally {
            YzuiJeiStyle.restoreContent(previous);
        }
    }
}
