package undergrass.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 缩小之门：任意门式的单侧通道。
 *
 * 门板按原版 DoorBlock 正常开关；在门板的**对侧**（HORIZONTAL_FACING 所指的一边）
 * 始终叠一块 3px 厚的实心背板：
 * - 从背板那侧看，门是一堵木板墙，永远走不进来（"另一边堵着"）；
 * - 从门板那侧打开门后，可以走进门格，但被背板挡住，穿不到另一侧。
 *
 * 背板渲染暂用原版橡木木板纹理（shrink_door_back 模型），门内透视"能看见后面"留待后续。
 * 门本体模型、掉落、无配方、开关行为都沿用原版门，不改。
 */
public final class ShrinkDoorBlock extends DoorBlock {
    /** 背板在 FACING 方向那一侧的 3px 薄板；四个方向预先算好，热路径只做一次 or。 */
    private static final VoxelShape BACK_EAST = Block.box(13, 0, 0, 16, 16, 16);
    private static final VoxelShape BACK_WEST = Block.box(0, 0, 0, 3, 16, 16);
    private static final VoxelShape BACK_NORTH = Block.box(0, 0, 0, 16, 16, 3);
    private static final VoxelShape BACK_SOUTH = Block.box(0, 0, 13, 16, 16, 16);

    public ShrinkDoorBlock(BlockBehaviour.Properties properties, BlockSetType type) {
        super(type, properties);
    }

    private static VoxelShape backShape(BlockState state) {
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        return switch (facing) {
            case EAST -> BACK_EAST;
            case WEST -> BACK_WEST;
            case NORTH -> BACK_NORTH;
            case SOUTH -> BACK_SOUTH;
            default -> BACK_SOUTH; // 门只有水平朝向，UP/DOWN 不可达
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                                  CollisionContext context) {
        return Shapes.or(super.getShape(state, level, pos, context), backShape(state));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                           CollisionContext context) {
        return Shapes.or(super.getCollisionShape(state, level, pos, context), backShape(state));
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.or(super.getInteractionShape(state, level, pos), backShape(state));
    }
}
