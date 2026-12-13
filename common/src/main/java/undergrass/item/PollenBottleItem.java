package undergrass.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.registry.UGRegistries;

/**
 * 花粉瓶：把里面的花粉倒出来，像挖 / 放蜂巢那样可逆搬运。
 * 瓶上带 BLOCK_ENTITY_DATA，放回去时巢内占用数据一并读回；倒出后瓶子回到玻璃瓶。
 */
public final class PollenBottleItem extends Item {
    public PollenBottleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        Player player = context.getPlayer();
        BlockPos clicked = context.getClickedPos();
        BlockPos target = clicked.relative(context.getClickedFace());
        BlockState atTarget = level.getBlockState(target);
        if (!atTarget.isAir() && !atTarget.canBeReplaced()) {
            // 点到的位置本身就是可替换的方块时，就地替换（例如另一个花粉方块）。
            target = clicked;
            if (!level.getBlockState(target).canBeReplaced()) {
                return InteractionResult.PASS;
            }
        }

        level.setBlock(target, UGRegistries.POLLEN.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                        context.getHorizontalDirection().getOpposite()), 3);
        CustomData data = context.getItemInHand().get(DataComponents.BLOCK_ENTITY_DATA);
        if (data != null && level.getBlockEntity(target) instanceof PollenBlockEntity pollen) {
            pollen.loadFrom(data.copyTag());
        }

        undergrass.pollen.PollenDustFx.burst(level, target, undergrass.pollen.PollenDustFx.Mode.POUR); // 放下

        if (player != null && !player.getAbilities().instabuild) {
            player.setItemInHand(context.getHand(), new ItemStack(Items.GLASS_BOTTLE));
        }
        return InteractionResult.SUCCESS;
    }
}
