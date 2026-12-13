package undergrass.pollen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import undergrass.blockentity.PollenBlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * 把巢内占用数据里的精灵放出来。
 * 原版蜂巢只从 FACING 一侧放出；这里按用户口径**所有朝向都试**，
 * 每只精灵轮流检查六面，跳过碰撞形状非空的那一面，防止卡在墙里。
 */
public final class PollenRelease {
    private PollenRelease() {
    }

    public static List<Entity> releaseAll(Level level, BlockPos pos, PollenBlockEntity pollen) {
        List<Entity> released = new ArrayList<>();
        for (PollenBlockEntity.Occupant occupant : pollen.occupants()) {
            Direction direction = freeDirection(level, pos);
            if (direction == null) {
                // 六面全被堵：放在花粉方块原位，方块随后会被移除成空气。
                direction = null;
            }
            CompoundTag data = occupant.entityData().copy();
            Entity entity = EntityType.loadEntityRecursive(data, level, e -> e);
            if (entity == null) {
                continue; // 精灵实体类型尚未注册时不崩，落地后自动生效
            }
            BlockPos out = direction == null ? pos : pos.relative(direction);
            double stepX = direction == null ? 0.0D : direction.getStepX() * 0.15D;
            double stepY = direction == null ? 0.0D : direction.getStepY() * 0.15D;
            double stepZ = direction == null ? 0.0D : direction.getStepZ() * 0.15D;
            entity.moveTo(out.getX() + 0.5D + stepX,
                    out.getY() + 0.5D + stepY,
                    out.getZ() + 0.5D + stepZ,
                    level.random.nextFloat() * 360.0F, 0.0F);
            level.addFreshEntity(entity);
            released.add(entity);
        }
        pollen.occupants().clear();
        pollen.setChanged();
        return released;
    }

    /** 第一个碰撞形状为空的朝向；六面都堵返回 null。 */
    private static Direction freeDirection(Level level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos out = pos.relative(direction);
            BlockState state = level.getBlockState(out);
            if (state.getCollisionShape(level, out).isEmpty()) {
                return direction;
            }
        }
        return null;
    }
}
