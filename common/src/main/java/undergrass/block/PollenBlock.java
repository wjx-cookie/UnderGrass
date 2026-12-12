package undergrass.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.registry.UGRegistries;

/**
 * 花粉方块：沉重核心只借模型（8x8 单面贴图、cube_all），不继承它的其它属性。
 * 用户明给的属性：有重力、不可破坏、对它放方块直接替换、是花粉精灵的巢。
 */
public final class PollenBlock extends FallingBlock implements EntityBlock {
    public static final MapCodec<PollenBlock> CODEC = simpleCodec(PollenBlock::new);

    @Override
    public MapCodec<PollenBlock> codec() {
        return CODEC;
    }

    public PollenBlock(Properties properties) {
        super(properties);
    }

    /** 放方块直接替换掉花粉，而不是先破坏再放。 */
    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return true;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PollenBlockEntity(pos, state);
    }
}
