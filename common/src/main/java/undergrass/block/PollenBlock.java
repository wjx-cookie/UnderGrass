package undergrass.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.pollen.PollenDustFx;

/**
 * 花粉方块：沉重核心模型整份复制进自己的 json（不引用原版 id），
 * 不继承硬度/活塞/音效/稀有度。用户明给：有重力、不可破坏、
 * 对它放方块直接替换、是花粉精灵的巢。
 * 水平 FACING 沿原版蜂巢的放置朝向保留，但放出精灵不再只看正面：
 * 六面都试、跳过碰撞形状非空的朝向，防止卡墙。
 */
public final class PollenBlock extends FallingBlock implements EntityBlock {
    public static final MapCodec<PollenBlock> CODEC = simpleCodec(PollenBlock::new);

    @Override
    public MapCodec<PollenBlock> codec() {
        return CODEC;
    }

    public PollenBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    public void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    /** 原版蜂巢的放置朝向：玩家水平朝向的反方向。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                context.getHorizontalDirection().getOpposite());
    }

    /** 落/跳回花粉块上：扬起一小把花粉尘埃。 */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        super.fallOn(level, state, pos, entity, fallDistance);
        PollenDustFx.burst(level, pos, PollenDustFx.Mode.STEP);
    }

    /** 在花粉块上走动/跳跃时偶发零星尘埃。 */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level.random.nextInt(8) == 0) {
            PollenDustFx.burst(level, pos, PollenDustFx.Mode.STEP, 2);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PollenBlockEntity(pos, state);
    }
}
