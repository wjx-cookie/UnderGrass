package undergrass.pollen;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.registry.UGRegistries;

/** 玻璃瓶右键花粉方块：收走方块并把巢内数据带进花粉瓶。 */
public final class PollenBottling {
    private PollenBottling() {
    }

    public static EventResult onRightClickBlock(Player player, InteractionHand hand,
                                                 BlockPos pos, Direction face) {
        if (hand != InteractionHand.MAIN_HAND) {
            return EventResult.pass();
        }
        Level level = player.level();
        if (level.isClientSide) {
            return EventResult.pass();
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Items.GLASS_BOTTLE)) {
            return EventResult.pass();
        }
        if (!level.getBlockState(pos).is(UGRegistries.POLLEN.get())) {
            return EventResult.pass();
        }

        CompoundTag tag = new CompoundTag();
        if (level.getBlockEntity(pos) instanceof PollenBlockEntity pollen) {
            pollen.saveTo(tag); // 已在巢内的精灵随瓶带走，外面的不走
        }
        ItemStack bottle = new ItemStack(UGRegistries.POLLEN_BOTTLE.get());
        if (!tag.isEmpty()) {
            bottle.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
        }

        PollenDustFx.burst(level, pos, PollenDustFx.Mode.BOTTLE); // 装走
        // 花粉不可破坏：直接移除方块，不走破坏 / 掉落。
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (stack.isEmpty()) {
            player.setItemInHand(hand, bottle);
        } else if (!player.getInventory().add(bottle)) {
            player.drop(bottle, false);
        }
        return EventResult.interruptTrue();
    }
}
