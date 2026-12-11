package top.csituka.youzaiworldcore.mixin.client.compat;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.BooleanSupplier;
import mezz.jei.common.gui.JeiGuiColors;
import mezz.jei.gui.input.GuiTextFieldFilter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import top.csituka.youzaiworldcore.client.render.YzuiJeiStyle;

/** 搜索外框由 JEI 单独绘制，正文继续使用原生格式化、选区和光标坐标。 */
@Mixin(value = GuiTextFieldFilter.class, remap = false)
public abstract class JeiSearchFieldYzuiMixin {
    @Shadow @Final private BooleanSupplier filterEmpty;

    @WrapMethod(method = "extractForegroundRenderState")
    private void youzaiworldcore$text(GuiGraphicsExtractor g,
            Operation<Void> original) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float delta = g.partialTicks();
        // 每帧读取色板，主题开关或明暗变化不需要重新输入搜索文字。
        if (filterEmpty != null && YzuiJeiStyle.inGame()) {
            ((EditBox) (Object) this).setTextColor(JeiGuiColors.getColor(filterEmpty.getAsBoolean()
                    ? JeiGuiColors.GuiColor.SEARCH_FIELD_ERROR_TEXT : JeiGuiColors.GuiColor.SEARCH_FIELD_TEXT));
        }
        boolean previous = YzuiJeiStyle.beginContent();
        try {
            original.call(g, mouseX, mouseY, delta);
        } finally {
            YzuiJeiStyle.restoreContent(previous);
        }
    }
}
