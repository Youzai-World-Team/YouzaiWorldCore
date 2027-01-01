package top.csituka.youzaiworldcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import top.csituka.youzaiworldcore.realm.YouzaiTravel;

/** 归潮石在悠哉世界中提供无需罗盘的返程通道。 */
@SuppressWarnings("null")
final class HomewardStoneBlock extends Block {
    HomewardStoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        if (level.dimension() != YouzaiTravel.WORLD || !player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            YouzaiTravel.request(serverPlayer, pos.immutable());
        }
        return InteractionResult.SUCCESS;
    }
}
