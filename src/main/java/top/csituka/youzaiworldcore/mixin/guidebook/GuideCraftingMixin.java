package top.csituka.youzaiworldcore.mixin.guidebook;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import top.csituka.youzaiworldcore.guidebook.GuideConditions;

/** 原版和使用原版合成结果槽的模组共用的服务端合成事件。 */
@Mixin(ResultSlot.class)
public final class GuideCraftingMixin {
    @Shadow @Final private Player player;
    @Shadow private int removeCount;
    @Inject(method = "checkTakeAchievements", at = @At("HEAD"))
    private void youzaiworldcore$guideCraft(ItemStack stack, CallbackInfo info) {
        if (removeCount > 0 && player instanceof ServerPlayer target && !stack.isEmpty()) GuideConditions.trigger(target,
                Identifier.withDefaultNamespace("craft_item"), BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
