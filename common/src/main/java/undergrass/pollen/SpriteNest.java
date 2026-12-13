package undergrass.pollen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.config.SpriteSettings;
import undergrass.entity.PollenSprite;
import undergrass.registry.UGRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * 巢相关的低频逻辑：3 只上限、无家可归者优先入住未满的巢、
 * 巢未满时随机一只分裂成两个幼年。每 100 tick 由精灵调一次，静止不跑扫描。
 */
public final class SpriteNest {
    private SpriteNest() {
    }

    public static String entityId(PollenSprite sprite) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(sprite.getType()).toString();
    }

    /** 半径内按步长采样找花粉方块实体，避开大范围逐格扫描。 */
    private static List<BlockPos> nestsNear(ServerLevel level, BlockPos centre, double radius) {
        List<BlockPos> out = new ArrayList<>();
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x += 2) {
            for (int y = -2; y <= 2; y += 2) {
                for (int z = -r; z <= r; z += 2) {
                    if (x * x + z * z > radius * radius) {
                        continue;
                    }
                    BlockPos at = centre.offset(x, y, z);
                    if (level.getBlockState(at).is(UGRegistries.POLLEN.get())
                            && level.getBlockEntity(at) instanceof PollenBlockEntity) {
                        out.add(at);
                    }
                }
            }
        }
        return out;
    }

    private static PollenBlockEntity beAt(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof PollenBlockEntity be ? be : null;
    }

    public static boolean hasVacantNestNear(ServerLevel level, BlockPos centre) {
        int max = SpriteSettings.get().maxPerNest;
        for (BlockPos pos : nestsNear(level, centre, SpriteSettings.get().nestSearchRadius)) {
            PollenBlockEntity be = beAt(level, pos);
            if (be != null && be.occupantCount() < max) {
                return true;
            }
        }
        return false;
    }

    /** 把精灵收回巢的 Bees 数据层，实体本身消失（归巢 / 入住共用）。 */
    public static void enter(ServerLevel level, BlockPos pos, PollenBlockEntity be,
                            PollenSprite sprite) {
        if (be.occupantCount() >= SpriteSettings.get().maxPerNest) {
            return;
        }
        be.addOccupant(sprite.nestData(entityId(sprite)), 0, 0);
        sprite.discard();
    }

    private static void enterAsData(ServerLevel level, BlockPos pos, PollenBlockEntity be,
                                   CompoundTag data) {
        if (be.occupantCount() >= SpriteSettings.get().maxPerNest) {
            return;
        }
        data.putBoolean("undergrass_juvenile", true);
        data.remove("undergrass_growth");
        be.addOccupant(data, 0, 0);
    }

    /** 巢内 NBT / 周围实体 → 一个可分裂的来源，并把原占用或原实体移除。 */
    private static CompoundTag takeSource(ServerLevel level, BlockPos nestPos,
                                          PollenBlockEntity be) {
        if (be.occupantCount() > 0) {
            int index = level.random.nextInt(be.occupantCount());
            CompoundTag data = be.occupants().get(index).entityData().copy();
            be.occupants().remove(index);
            be.setChanged();
            return data;
        }
        // 空巢：选周围一只精灵
        double r = SpriteSettings.get().nestSearchRadius;
        AABB box = new AABB(nestPos.getX() - r, nestPos.getY() - r, nestPos.getZ() - r,
                nestPos.getX() + r, nestPos.getY() + r, nestPos.getZ() + r);
        List<PollenSprite> near = new ArrayList<>(level.getEntitiesOfClass(PollenSprite.class, box));
        near.removeIf(s -> s.isRemoved() || s.isTamed() || s.isJuvenile());
        if (near.isEmpty()) {
            return null;
        }
        PollenSprite chosen = near.get(level.random.nextInt(near.size()));
        CompoundTag data = chosen.nestData(entityId(chosen));
        chosen.discard();
        return data;
    }

    /** 1→2、幼年占位、仅夜间低频带冷却；一只入住、一只回自己原来的巢。 */
    private static void trySplit(ServerLevel level, PollenSprite sprite,
                                 BlockPos nestPos, PollenBlockEntity be) {
        if (!PollenSprite.isNight(level) || sprite.isTamed() || sprite.isJuvenile()) {
            return;
        }
        if (sprite.splitCooldown() > 0 || be.occupantCount() >= SpriteSettings.get().maxPerNest) {
            return;
        }
        CompoundTag source = takeSource(level, nestPos, be);
        if (source == null) {
            return;
        }
        // 一只入住这个未满的巢
        enterAsData(level, nestPos, be, source.copy());
        // 另一只带着原巢坐标留在世界里，由后续低频 update 收编
        PollenSprite other = PollenSprite.fromNestData(level, nestPos, source);
        if (other != null) {
            other.markJuvenile();
            level.addFreshEntity(other);
        }
        sprite.resetSplitCooldown(SpriteSettings.get().splitIntervalTicks);
        PollenDustFx.burst(level, nestPos, PollenDustFx.Mode.BREAK, 4);
    }

    /** 低频主入口：入住 > 分裂。 */
    public static void update(ServerLevel level, PollenSprite sprite) {
        if (sprite.isTamed() || sprite.isRemoved()) {
            return;
        }
        List<BlockPos> nests = nestsNear(level, sprite.blockPosition(),
                SpriteSettings.get().nestSearchRadius);
        if (nests.isEmpty()) {
            return;
        }
        int max = SpriteSettings.get().maxPerNest;
        BlockPos target = null;
        PollenBlockEntity targetBe = null;
        for (BlockPos pos : nests) {
            PollenBlockEntity be = beAt(level, pos);
            if (be != null && be.occupantCount() < max) {
                target = pos;
                targetBe = be;
                break;
            }
        }
        if (target == null || targetBe == null) {
            return;
        }
        if (sprite.nestPos() == null) {
            // 无家可归者优先入住
            sprite.setNest(target);
            enter(level, target, targetBe, sprite);
            return;
        }
        trySplit(level, sprite, target, targetBe);
    }
}
