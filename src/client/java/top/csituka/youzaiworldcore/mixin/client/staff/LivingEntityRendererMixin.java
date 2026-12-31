package top.csituka.youzaiworldcore.mixin.client.staff;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.renderer.staff.RainbowOutfit;
import top.csituka.youzaiworldcore.client.renderer.staff.SixSevenGesture;

/** 让手持物、彩虹装扮和掌心数字跟随同一对手臂。 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<S extends LivingEntityRenderState> {
    @Shadow protected EntityModel<? super S> model;

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V"))
    private void youzaiworldcore$poseForLayers(S state, PoseStack poses, SubmitNodeCollector collector,
            CameraRenderState camera, CallbackInfo ci) {
        SixSevenGesture.poseArms(state, model);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void youzaiworldcore$submitStaffEffects(S state, PoseStack poses, SubmitNodeCollector collector,
            CameraRenderState camera, CallbackInfo ci) {
        if (!RainbowOutfit.isActive(state) && SixSevenGesture.get(state) == null) return;
        // 无附加渲染层时原版尚未设置动画，有附加层时模型也可能已被改动。
        model.setupAnim(state);
        SixSevenGesture.captureHands(state, model, poses);
        RainbowOutfit.submitModel(state, model, poses, collector);
    }
}
