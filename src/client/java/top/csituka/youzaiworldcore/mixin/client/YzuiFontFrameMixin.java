package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.render.YzuiTypography;

/** 区分世界与界面共用的 Font，屏幕打开时也不改变名牌、告示牌的测宽。 */
@Mixin(GameRenderer.class)
public abstract class YzuiFontFrameMixin {
    @WrapMethod(method = "extract")
    private void youzaiworldcore$extract(DeltaTracker delta, boolean renderLevel, Operation<Void> original) {
        YzuiTypography.inFrame(false, () -> original.call(delta, renderLevel));
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    private void youzaiworldcore$gui(Gui gui, DeltaTracker delta, boolean level, boolean hud, Operation<Void> original) {
        YzuiTypography.inFrame(true, () -> original.call(gui, delta, level, hud));
    }

    @WrapMethod(method = "render")
    private void youzaiworldcore$render(Operation<Void> original) {
        YzuiTypography.inFrame(false, () -> original.call());
    }
}
