package top.csituka.youzaiworldcore.mixin.guidebook;

import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.guidebook.GuideBookManager;

/** 使用原版已确认的物品栏变化事件及时记录条件，保留原版进度触发流程。 */
@Mixin(InventoryChangeTrigger.class)
public final class GuideInventoryMixin {
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void youzaiworldcore$guideInventory(ServerPlayer player, Inventory inventory, ItemStack stack, CallbackInfo info) {
        GuideBookManager.captureInventory(player);
    }
}
