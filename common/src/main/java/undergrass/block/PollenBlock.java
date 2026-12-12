package undergrass.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.registry.UGRegistries;

/**
 * 花粉方块：沉重核心只借模型（8x8 单面贴图、cube_all），不继承它的其它属性。
 * 用户明给的属性：有重力、不可破坏、对它放方块直接替换、是花粉精灵的巢。
 * 归巢口径照原版 BeehiveBlock：带水平 FACING，供日后从巢正面放出精灵。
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

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PollenBlockEntity(pos, state);
    }
}
