package top.csituka.youzaiworldcore.mixin;

import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior.DispenseResult;
import net.minecraft.core.dispenser.GrowPlantDispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.event.BoneMealSugarCaneDispenserBehavior;

/** 数据驱动发射器中的骨粉仍使用模组原有的甘蔗催熟、返还与弹出规则。 */
@Mixin(GrowPlantDispenseBehavior.class)
public abstract class BoneMealSugarCaneDispenserMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private void youzaiworldcore$growSugarCane(BlockSource source, ItemStack stack,
            CallbackInfoReturnable<DispenseResult> callback) {
        if (stack.is(Items.BONE_MEAL)) callback.setReturnValue(BoneMealSugarCaneDispenserBehavior.execute(source, stack));
    }
}
