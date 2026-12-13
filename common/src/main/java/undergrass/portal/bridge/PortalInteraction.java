package undergrass.portal.bridge;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import undergrass.portal.PortalEnd;
import undergrass.portal.PortalPair;
import undergrass.registry.UGRegistries;

/**
 * 跨门交互：准星落在「门里那扇对门」上时，右键转发到另一维度那扇绑定门，
 * 开 / 关它，就像真的伸手过去打开对面的门。
 *
 * 纯服务端：用玩家眼位 + 视线向量与背板平面求交，算出准星在门画面里的局部
 * UV。命中中央子画面 → 转发到另一维度的绑定门；命中画面其余区域 → 沿漏斗
 * 把 (u,v) 映射成对面的一条射线，把右键转给第一个「可切换状态」的方块
 * （活板门 / 栅栏门 / 拉杆 / 按钮 / 音符盒等），等于能隔着门摆弄对面东西。
 *
 * 容器菜单、实体交互不做：那需要一份远端 Level 的玩家代理或第二客户端世界，
 * 超出最终档口径；对面那侧可用「半走时」让方块实体与计划刻跑起来。
 * 不写自定义包、不碰客户端渲染管线，也不改门本体的开关键行为。
 */
public final class PortalInteraction {
    /** 与 PortalRenderer#drawInner 的子画面范围一致。 */
    private static final float INNER_LO = 0.36F;
    private static final float INNER_HI = 0.64F;
    /** 能够"够到"对门的距离上限。 */
    private static final double MAX_REACH = 24.0D;

    private PortalInteraction() {
    }

    public static EventResult onRightClickBlock(Player player, InteractionHand hand,
                                                 BlockPos pos, Direction face) {
        if (hand != InteractionHand.MAIN_HAND || player.level().isClientSide
                || !(player instanceof ServerPlayer serverPlayer)
                || !(player.level() instanceof ServerLevel level)) {
            return EventResult.pass();
        }
        BlockPos lower = pos;
        BlockState here = level.getBlockState(lower);
        if (!here.is(UGRegistries.SHRINK_DOOR.get())) {
            return EventResult.pass();
        }
        if (here.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            lower = lower.below();
            here = level.getBlockState(lower);
        }
        if (!here.is(UGRegistries.SHRINK_DOOR.get()) || !here.getValue(BlockStateProperties.OPEN)) {
            return EventResult.pass(); // 门没开就看不见画面，谈不上跨门交互
        }

        PortalEnd end = PortalLogic.endAt(level, lower);
        PortalPair pair = PortalLogic.state().pairOf(end);
        if (pair == null) {
            return EventResult.pass(); // 未绑定：还没有另一边
        }

        int facing = here.getValue(BlockStateProperties.HORIZONTAL_FACING).get3DDataValue();
        int stepX = facing == 5 ? 1 : (facing == 4 ? -1 : 0);
        int stepZ = facing == 3 ? 1 : (facing == 2 ? -1 : 0);
        Vec3 eye = player.getEyePosition();
        double dx = eye.x - (lower.getX() + 0.5D);
        double dz = eye.z - (lower.getZ() + 0.5D);
        // 背板在 facing 所指那一侧：站在那侧只看得见木板墙，不能交互。
        if (dx * stepX + dz * stepZ > 0.0D) {
            return EventResult.pass();
        }

        // 背板平面常量坐标（1px 层，和 ShrinkDoorBlock / PortalRenderer 同一口径）。
        double plane = switch (facing) {
            case 2 -> lower.getZ() + 0.0625D;  // NORTH
            case 3 -> lower.getZ() + 0.9375D;  // SOUTH
            case 4 -> lower.getX() + 0.0625D;  // WEST
            default -> lower.getX() + 0.9375D; // EAST
        };
        Vec3 look = player.getLookAngle();
        boolean alongX = facing == 4 || facing == 5;
        double dir = alongX ? look.x : look.z;
        if (Math.abs(dir) < 1.0E-6D) {
            return EventResult.pass(); // 视线与门面平行
        }
        double t = (plane - (alongX ? eye.x : eye.z)) / dir;
        if (t <= 0.0D || t > MAX_REACH) {
            return EventResult.pass();
        }
        Vec3 hit = eye.add(look.scale(t));
        float u = (float) (alongX ? hit.z - lower.getZ() : hit.x - lower.getX());
        float v = (float) ((hit.y - lower.getY()) / 2.0D);

        ServerLevel farLevel = PortalLogic.levelAt(level.getServer(), pair.other(end).dim());
        if (farLevel == null) {
            return EventResult.pass();
        }

        boolean onInner = u >= INNER_LO && u <= INNER_HI && v >= INNER_LO && v <= INNER_HI;
        if (!onInner) {
            // 画面其余区域：隔着门摆弄对面的东西。
            return forwardToFarBlock(farLevel, pair.other(end), player, u, v);
        }

        PortalEnd far = pair.other(end);
        BlockPos farLower = BlockPos.of(far.packed());
        BlockState farState = farLevel.getBlockState(farLower);
        if (!farState.is(UGRegistries.SHRINK_DOOR.get())) {
            return EventResult.pass();
        }
        boolean opening = !farState.getValue(BlockStateProperties.OPEN);
        // 走原版 DoorBlock.setOpen：上下半格、邻居更新、gameEvent 一次带齐。
        ((DoorBlock) farState.getBlock()).setOpen(null, farLevel, farState, farLower, opening);
        // 声音播在对面维度玩家听不到，在本侧补一记同款反馈。
        level.playSound(null, lower, opening ? BlockSetType.OAK.doorOpen()
                : BlockSetType.OAK.doorClose(), SoundSource.BLOCKS, 0.6F, 1.0F);
        return EventResult.interruptTrue();
    }

    /**
     * (u,v) → 对面那条射线：与 PortalSnapshot.capture 的采样几何同口径
     * （沿 far.facing 前进 depth，横向 spread 沿门右轴，rise 竖直），
     * 找第一个有碰撞的非空气方块，只把「状态可切换」的白名单方块转过去。
     */
    private static EventResult forwardToFarBlock(ServerLevel farLevel, PortalEnd far,
                                                  Player player, float u, float v) {
        Direction facing = Direction.from3DDataValue(far.facing());
        BlockPos farLower = BlockPos.of(far.packed());
        int sideX = facing.getStepZ();
        int sideZ = facing.getStepX();
        int spread = (int) Math.round((u - 0.5D) * 16.0D);
        int rise = (int) Math.round(v * 6.0D) - 1;
        for (int depth = 1; depth <= 6; depth++) {
            BlockPos at = new BlockPos(
                    farLower.getX() + facing.getStepX() * depth + sideX * spread,
                    farLower.getY() + rise,
                    farLower.getZ() + facing.getStepZ() * depth + sideZ * spread);
            BlockState state = farLevel.getBlockState(at);
            if (state.isAir() || state.getCollisionShape(farLevel, at).isEmpty()) {
                continue;
            }
            if (!isSwitchable(state)) {
                return EventResult.pass(); // 命中了普通方块，本门照常开关
            }
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at),
                    facing.getOpposite(), at, false);
            // 用原版自己的 useWithoutItem，不手写状态切换；对面的 setBlock、
            // 音效、gameEvent、红石更新都照常发生，只是发起者是这侧的玩家。
            state.useWithoutItem(farLevel, player, hit);
            return EventResult.interruptTrue();
        }
        return EventResult.pass();
    }

    /** 只转「纯状态切换」类：不需要远端玩家代理、不会开跨维度菜单。 */
    private static boolean isSwitchable(BlockState state) {
        var block = state.getBlock();
        return block instanceof DoorBlock || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock || block instanceof LeverBlock
                || block instanceof ButtonBlock || block instanceof NoteBlock;
    }
}
