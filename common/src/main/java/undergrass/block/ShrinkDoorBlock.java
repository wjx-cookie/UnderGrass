package undergrass.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 缩小之门：任意门式的单侧通道。
 *
 * 门板按原版 DoorBlock 正常开关；在门板的**对侧**（HORIZONTAL_FACING 所指的一边）
 * 始终叠一块近乎零厚度（1px）的背板平面：
 * - 从背板那侧看，门是一堵木板墙，永远走不进来（"另一边堵着"）；
 * - 从门板那侧打开门后，可以走进门格，但被背板挡住，穿不到另一侧。
 *
 * 背板渲染暂用原版橡木木板纹理（shrink_door_back 模型）：拆成中心面 +
 * 4 条薄侧面门框，全部落在同一 1px 层、严格在 [0,16] 方块格内、互不重叠，
 * 既不越格也不与门板共面闪烁。门内透视"能看见后面"留待后续。
 * 门本体模型、掉落、无配方、开关行为都沿用原版门，不改。
 */
public final class ShrinkDoorBlock extends DoorBlock {
    /**
     * 背板碰撞只占 1px：几乎是零厚度的平面，不挤占门格内部空间。
     * 四个方向预先算好，热路径只做一次 or。
     * 渲染上的 4 条薄侧面门框（shrink_door_back）只是视觉凸出 1px，不进碰撞。
     */
    private static final VoxelShape BACK_EAST = Block.box(15, 0, 0, 16, 16, 16);
    private static final VoxelShape BACK_WEST = Block.box(0, 0, 0, 1, 16, 16);
    private static final VoxelShape BACK_NORTH = Block.box(0, 0, 0, 16, 16, 1);
    private static final VoxelShape BACK_SOUTH = Block.box(0, 0, 15, 16, 16, 16);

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

    /**
     * 首次「关→开」的那一刻才在另一维度生成并绑定对应门。开门本身不传送，
     * 玩家自己走进门格才传（见 PortalLogic#teleportCrossers）。
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        boolean wasOpen = state.getValue(BlockStateProperties.OPEN);
        InteractionResult result = super.useWithoutItem(state, level, pos, player, hit);
        if (!wasOpen && !level.isClientSide && level instanceof ServerLevel server
                && player instanceof ServerPlayer serverPlayer) {
            BlockPos lower = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    == DoubleBlockHalf.UPPER ? pos.below() : pos;
            BlockState lowerState = level.getBlockState(lower);
            if (lowerState.is(this) && lowerState.getValue(BlockStateProperties.OPEN)) {
                undergrass.portal.bridge.PortalLogic.onFirstOpen(server, lower, serverPlayer);
            }
        }
        return result;
    }

    /** 记一次玩家主动破坏；爆炸 / 命令等无玩家破坏由每 tick 对账兜底。 */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            undergrass.portal.bridge.PortalLogic.notePlayerBreak(
                    undergrass.portal.bridge.PortalLogic.PlayerRef.of(player), level, pos);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
