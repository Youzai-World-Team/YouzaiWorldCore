package top.csituka.youzaiworldcore.mixin.client.staff;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.client.renderer.staff.SixSevenGesture;

/** 第一人称也显示交替抬起的双手，复用原版皮肤、袖口和当前手持物。 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
@SuppressWarnings("null")
public abstract class FirstPersonHandsAndItemsRendererMixin {
    @Shadow private void renderPlayerHand(PoseStack poses, SubmitNodeCollector collector, int light,
            HumanoidArm arm, PlayerRenderState player) { throw new AssertionError(); }

    // 等原版确认玩家和本帧双手状态有效，再接管默认的挥手动画。
    @Inject(method = "submitHandsWithItems", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;swingAnimation:F"), cancellable = true)
    private void youzaiworldcore$showGesture(float partialTick, PoseStack poses, SubmitNodeCollector collector,
            PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        if (hands.isScoping) return;
        SixSevenGesture gesture = SixSevenGesture.get(player.avatarRenderState);
        if (gesture == null) return;
        youzaiworldcore$showPalm(poses, collector, player, hands, gesture, HumanoidArm.RIGHT);
        youzaiworldcore$showPalm(poses, collector, player, hands, gesture, HumanoidArm.LEFT);
        ci.cancel();
    }

    @Unique
    private void youzaiworldcore$showPalm(PoseStack poses, SubmitNodeCollector collector, PlayerRenderState player,
            FirstPersonHandsAndItemsRenderState hands, SixSevenGesture gesture, HumanoidArm arm) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        int light = player.avatarRenderState.lightCoords;
        poses.pushPose();
        gesture.positionFirstPersonPalm(poses, side);
        poses.pushPose();
        gesture.positionFirstPersonArm(poses, side);
        renderPlayerHand(poses, collector, light, arm, player);
        poses.popPose();
        ItemStackRenderState item = arm == player.avatarRenderState.mainArm
                ? hands.mainHandRenderState : hands.offHandRenderState;
        gesture.submitFirstPersonItem(poses, collector, side, item, light);
        poses.popPose();
    }
}
