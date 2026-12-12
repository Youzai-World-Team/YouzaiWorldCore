package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 使用实际交互者关联陶罐效果，不再根据附近是否站着管理员猜测。 */
@Mixin(DecoratedPotBlock.class)
public abstract class DecoratedPotBlockInteractionMixin {
    @WrapMethod(method = "useItemOn")
    private InteractionResult youzaiworldcore$ownedItemInteraction(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        if (player instanceof ServerPlayer serverPlayer) {
            return InvisibilityManager.withActor(serverPlayer,
                    () -> original.call(stack, state, level, pos, player, hand, hit));
        }
        return original.call(stack, state, level, pos, player, hand, hit);
    }

    @WrapMethod(method = "useWithoutItem")
    private InteractionResult youzaiworldcore$ownedInteraction(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit, Operation<InteractionResult> original) {
        if (player instanceof ServerPlayer serverPlayer) {
            return InvisibilityManager.withActor(serverPlayer,
                    () -> original.call(state, level, pos, player, hit));
        }
        return original.call(state, level, pos, player, hit);
    }
}
