package top.csituka.youzaiworldcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 避陨针的底座、铜杆和晶尖共用一个竖直方块，选取与碰撞均沿模型轮廓。 */
@SuppressWarnings("null")
final class MeteoriteRodBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(
            column(10, 0, 3), column(6, 3, 5), column(2, 5, 10),
            column(6, 10, 12), column(4, 12, 15), column(2, 15, 16));

    MeteoriteRodBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
