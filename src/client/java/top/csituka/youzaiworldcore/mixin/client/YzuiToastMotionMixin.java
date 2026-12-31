package top.csituka.youzaiworldcore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.FriendToast;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiMotion;
import top.csituka.youzaiworldcore.client.animation.YzuiToastMotion;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;

/** 只在原版的单条通知矩阵内调整位移及透明度，不影响其他模组自绘通知和传送确认条。 */
@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
public abstract class YzuiToastMotionMixin {
    @Shadow private Toast.Visibility visibility;

    // 同一次绘制的坐标和透明度共用一帧。直接提供目标位置，避免重复测量正在播放的曲名。
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/Toast;xPos(IF)F"))
    private float youzaiworldcore$positionX(Toast toast, int screenWidth, float portion, Operation<Float> original,
            @Share("frame") LocalRef<YzuiMotion.Frame> frame) {
        boolean left = toast instanceof NowPlayingToast;
        if (!YzuiTheme.enabled() || !(left || toast instanceof SystemToast || toast instanceof AdvancementToast
                || toast instanceof FriendToast || toast instanceof RecipeToast || toast instanceof TutorialToast))
            return original.call(toast, screenWidth, portion);

        float shown = YzuiToastMotion.visibility(portion, visibility == Toast.Visibility.HIDE,
                GuiAnimationController.isEnabled());
        frame.set(shown >= 1f ? YzuiMotion.Frame.IDENTITY : new YzuiMotion.Frame(shown, 1f, 0f));
        return YzuiToastMotion.x(screenWidth, toast.width(), left, shown);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/Toast;yPos(I)F"))
    private float youzaiworldcore$positionY(Toast toast, int slot, Operation<Float> original,
            @Share("frame") LocalRef<YzuiMotion.Frame> frame) {
        return frame.get() == null ? original.call(toast, slot) : YzuiToastMotion.y(slot, toast instanceof NowPlayingToast);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/Toast;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;J)V"))
    private void youzaiworldcore$animate(Toast toast, GuiGraphicsExtractor g, Font font, long visibleMs,
            Operation<Void> original, @Share("frame") LocalRef<YzuiMotion.Frame> frame) {
        var current = frame.get();
        if (current == null || current == YzuiMotion.Frame.IDENTITY) {
            original.call(toast, g, font, visibleMs);
            return;
        }
        if (current.opacity() <= 0f) return;
        var previous = GuiAnimationController.pushContent(current);
        try {
            original.call(toast, g, font, visibleMs);
        } finally {
            GuiAnimationController.restoreContent(previous);
        }
    }
}
