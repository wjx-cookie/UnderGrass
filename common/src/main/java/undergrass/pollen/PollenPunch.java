package undergrass.pollen;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.registry.UGRegistries;

/** 空手左键花粉方块：花粉直接消失（不破坏、不掉落），巢内精灵被放出来。 */
public final class PollenPunch {
    private PollenPunch() {
    }

    public static EventResult onLeftClickBlock(Player player, InteractionHand hand,
                                               BlockPos pos, Direction face) {
        if (hand != InteractionHand.MAIN_HAND) {
            return EventResult.pass();
        }
        Level level = player.level();
        if (level.isClientSide) {
            return EventResult.pass();
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.isEmpty()) {
            return EventResult.pass();
        }
        if (!level.getBlockState(pos).is(UGRegistries.POLLEN.get())) {
            return EventResult.pass();
        }

        if (level.getBlockEntity(pos) instanceof PollenBlockEntity pollen) {
            PollenRelease.releaseAll(level, pos, pollen);
        }
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(UGRegistries.POLLEN_DUST.get(),
                    pos.getX() + 0.5D, pos.getY() + 0.4D, pos.getZ() + 0.5D,
                    16, 0.35D, 0.30D, 0.35D, 0.01D);
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        return EventResult.interruptTrue();
    }
}
