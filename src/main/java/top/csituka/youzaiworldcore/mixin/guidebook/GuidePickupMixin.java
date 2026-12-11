package top.csituka.youzaiworldcore.mixin.guidebook;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.guidebook.GuideBookManager;

/** 成功拾取后立即记录持物条件，避免物品在下一次轮询前被合成消耗而丢失提前进度。 */
@Mixin(LivingEntity.class)
public final class GuidePickupMixin {
    @Inject(method = "onItemPickup", at = @At("RETURN"))
    private void youzaiworldcore$guidePickup(ItemEntity item, CallbackInfo info) {
        if ((Object) this instanceof ServerPlayer player) GuideBookManager.captureInventory(player);
    }
}
