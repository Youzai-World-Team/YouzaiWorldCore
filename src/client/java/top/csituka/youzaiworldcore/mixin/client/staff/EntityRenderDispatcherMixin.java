package top.csituka.youzaiworldcore.mixin.client.staff;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.client.renderer.staff.RainbowOutfit;
import top.csituka.youzaiworldcore.client.renderer.staff.SixSevenGesture;

/** 让使用自定义渲染器的生物也能显示法杖标记，并复用原版的实体位置及骑乘偏移。 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void youzaiworldcore$extractStaffEffects(Entity entity, float partialTick,
            CallbackInfoReturnable<EntityRenderState> cir) {
        RainbowOutfit.extract(entity, partialTick, cir.getReturnValue());
        SixSevenGesture.extract(entity, partialTick, cir.getReturnValue());
    }

    @Inject(method = "submit", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit("
                    + "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
                    + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void youzaiworldcore$submitMarker(EntityRenderState state, CameraRenderState camera,
            double x, double y, double z, PoseStack poses, SubmitNodeCollector collector, CallbackInfo ci) {
        RainbowOutfit.submitMarker(state, poses, collector, camera);
        SixSevenGesture.submit(state, poses, collector, camera);
    }
}
