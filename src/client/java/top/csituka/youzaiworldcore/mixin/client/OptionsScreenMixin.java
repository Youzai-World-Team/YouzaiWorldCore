package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.screen.options.OptionsSettingsButtonPlacer;

/** 只扩展关闭 YZUI 时的原版选项主页。保留原生控件及遥测保护自身的显示规则。 */
@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Shadow @Final private HeaderAndFooterLayout layout;
    @Unique private LinearLayout youzaiworldcore$header;

    /** 标题之后的第一个子布局是视场角与在线选项行，后续原版代码仍向该行添加控件。 */
    @WrapOperation(method = "init", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/layouts/LinearLayout;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement youzaiworldcore$placeSettings(LinearLayout header, LayoutElement row,
            Operation<LayoutElement> original) {
        if (ClientExternalSettings.usesNewLayout() || ((Object) this).getClass() != OptionsScreen.class)
            return original.call(header, row);
        youzaiworldcore$header = header;
        OptionsSettingsButtonPlacer.addSettings((OptionsScreen) (Object) this, header);
        var result = original.call(header, row);
        OptionsSettingsButtonPlacer.addVolume(header);
        // 一行标题、三行控件及各行间距。原版会在窗口较矮时向上移动正文。
        layout.setHeaderHeight(9 + 3 * (20 + 4));
        return result;
    }

    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void youzaiworldcore$alignHeader(CallbackInfo ci) {
        if (youzaiworldcore$header == null || ClientExternalSettings.usesNewLayout()) return;
        layout.visitChildren(element -> {
            if (element instanceof GridLayout grid)
                OptionsSettingsButtonPlacer.align(youzaiworldcore$header, grid.getY());
        });
    }
}
