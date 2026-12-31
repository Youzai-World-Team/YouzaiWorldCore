package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** GUI 专用文字入口，同时覆盖直接绘制、可交互文字和工具提示，不修改世界文字。 */
@Mixin(GuiTextRenderState.class)
public abstract class YzuiTextMixin {
    // 字形准备可能晚于页面提取，创建文本快照时记录所属绘制层。
    @Unique private final boolean youzaiworldcore$themed = YzuiTheme.styleContent();
    @Unique private final boolean youzaiworldcore$oppoSans = YzuiTypography.useOppoSans();

    @WrapOperation(method = "ensurePrepared", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;"))
    private Font.PreparedText youzaiworldcore$prepare(Font font, FormattedCharSequence text, float x, float y,
            int color, boolean shadow, boolean includeEmpty, int background, Operation<Font.PreparedText> original) {
        text = YzuiTypography.display(text, youzaiworldcore$themed, youzaiworldcore$oppoSans);
        if (youzaiworldcore$themed) shadow = false;
        return original.call(font, text, x, y, color, shadow, includeEmpty, background);
    }
}
