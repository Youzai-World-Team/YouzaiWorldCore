package top.csituka.youzaiworldcore.mixin.client.staff;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.renderer.staff.SixSevenGesture;

/** 原版在真正绘制身体和护甲前会分别重设动画，须在每次重设后应用本帧的手势。 */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin {
    @Inject(method = "prepareModel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"))
    private void youzaiworldcore$poseArms(ModelFeatureRenderer.Submit<?> submit, CallbackInfo ci) {
        if (submit.state() instanceof LivingEntityRenderState state) {
            SixSevenGesture.poseArms(state, submit.model());
        }
    }
}
