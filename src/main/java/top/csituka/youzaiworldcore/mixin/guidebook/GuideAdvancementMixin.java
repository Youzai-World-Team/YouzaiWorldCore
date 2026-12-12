package top.csituka.youzaiworldcore.mixin.guidebook;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;

import org.jspecify.annotations.NonNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.guidebook.GuideConditions;

/** 在原版及模组进度完全达成后记录事件，保留原版发奖、通知和广播的全部行为。 */
@Mixin(PlayerAdvancements.class)
public abstract class GuideAdvancementMixin {
    @Shadow
    private ServerPlayer player;

    @Inject(method = "award", at = @At("RETURN"))
    private void youzaiworldcore$guideAdvancement(@NonNull AdvancementHolder advancement, String criterion,
            CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValue() && ((PlayerAdvancements) (Object) this).getOrStartProgress(advancement).isDone())
            GuideConditions.trigger(player, Identifier.withDefaultNamespace("advancement_completed"), advancement.id());
    }
}
