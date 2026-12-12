package undergrass.portal;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import undergrass.blockentity.ShrinkGrassBlockEntity;
import undergrass.config.DoorRules;
import undergrass.registry.UGRegistries;

/**
 * 缩小之门：手持骨粉右键原版两格高草丛，逐次粒子递增，满 3 次换成朝向玩家的门。
 * 上下两格视为一株整体，计数绑在这株草的方块实体上。
 */
public final class ShrinkDoorLogic {
    private ShrinkDoorLogic() {
    }

    private static final int UPDATE_FLAGS = 3; // Block.UPDATE_ALL

    public static EventResult onRightClickBlock(Player player, InteractionHand hand,
                                                 BlockPos pos, Direction face) {
        if (hand != InteractionHand.MAIN_HAND) {
            return EventResult.pass();
        }
        Level level = player.level();
        if (level.isClientSide || !DoorRules.isAllowed(level)) {
            return EventResult.pass();
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Items.BONE_MEAL)) {
            return EventResult.pass();
        }

        BlockPos lower = lowerHalf(level, pos);
        if (lower == null || !isIntact(level, lower)) {
            return EventResult.pass();
        }

        // 自定义草：先把离线期间的衰减一次补算回来；归 0 则变回原版高草。
        if (level.getBlockState(lower).is(UGRegistries.SHRINK_GRASS.get())) {
            BlockEntity existing = level.getBlockEntity(lower);
            if (existing instanceof ShrinkGrassBlockEntity grass) {
                if (grass.advanceDecay() && grass.getClicks() == 0) {
                    revertToVanillaGrass(level, lower);
                }
            }
        }

        // 首次点击：就地升级为带方块实体的自定义高草（外观照抄原版）。
        if (level.getBlockState(lower).is(Blocks.TALL_GRASS)) {
            upgradeToCustomGrass(level, lower);
        }

        if (!level.getBlockState(lower).is(UGRegistries.SHRINK_GRASS.get())) {
            return EventResult.interruptTrue();
        }
        BlockEntity blockEntity = level.getBlockEntity(lower);
        if (!(blockEntity instanceof ShrinkGrassBlockEntity grass)) {
            return EventResult.interruptTrue();
        }

        // 首次右键就算第 1 次点击。
        grass.noteClick();
        int count = grass.getClicks();
        spawnParticles(level, lower, count);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (count >= DoorRules.REQUIRED_CLICKS) {
            placeDoor(level, lower, player);
        }
        // 拦截原版骨粉逻辑，避免出现"掉一地草还顺带涨进度"。
        return EventResult.interruptTrue();
    }

    /** 把上下任意一格的点击归一到下半格。 */
    private static BlockPos lowerHalf(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.TALL_GRASS) && !state.is(UGRegistries.SHRINK_GRASS.get())) {
            return null;
        }
        return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                ? pos.below()
                : pos;
    }

    private static boolean isIntact(Level level, BlockPos lower) {
        BlockState lowerState = level.getBlockState(lower);
        if (!lowerState.is(Blocks.TALL_GRASS) && !lowerState.is(UGRegistries.SHRINK_GRASS.get())) {
            return false;
        }
        if (lowerState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER) {
            return false;
        }
        BlockState upperState = level.getBlockState(lower.above());
        return upperState.is(lowerState.getBlock())
                && upperState.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
    }

    public static void upgradeToCustomGrass(Level level, BlockPos lower) {
        Block block = UGRegistries.SHRINK_GRASS.get();
        level.setBlock(lower.above(), block.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), UPDATE_FLAGS);
        level.setBlock(lower, block.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), UPDATE_FLAGS);
    }

    /** 计数减到 0 时清掉方块实体，回到零开销的原版高草。 */
    public static void revertToVanillaGrass(Level level, BlockPos lower) {
        level.setBlock(lower.above(), Blocks.TALL_GRASS.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), UPDATE_FLAGS);
        level.setBlock(lower, Blocks.TALL_GRASS.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), UPDATE_FLAGS);
    }

    private static void spawnParticles(Level level, BlockPos lower, int count) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int index = Math.max(1, Math.min(count, DoorRules.REQUIRED_CLICKS)) - 1;
        int amount = DoorRules.PARTICLE_COUNTS[index];
        ParticleOptions particle = UGRegistries.SHRINK_SPORE.get();
        serverLevel.sendParticles(particle,
                lower.getX() + 0.5D, lower.getY() + 0.9D, lower.getZ() + 0.5D,
                amount, 0.45D, 0.6D, 0.45D, 0.02D);
    }

    private static void placeDoor(Level level, BlockPos lower, Player player) {
        // 门面朝玩家：门朝向取玩家水平朝向的反方向。
        Direction facing = player.getDirection().getOpposite();
        BlockState lowerDoor = UGRegistries.SHRINK_DOOR.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing)
                .setValue(BlockStateProperties.OPEN, false)
                .setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.RIGHT)
                .setValue(BlockStateProperties.POWERED, false)
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        BlockState upperDoor = lowerDoor
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        level.setBlock(lower.above(), upperDoor, UPDATE_FLAGS);
        level.setBlock(lower, lowerDoor, UPDATE_FLAGS);
    }
}
