package undergrass.light.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;

/**
 * 光源条件判定：水下熄灭。
 * 口径对齐主流动态光模组 —— 判定「光源所在格的流体是不是水」，
 * 而不是「附近有没有水」；水流（flowing_water）同样算水。
 *
 * 目前**只预留给花粉精灵**：实体落地后按 shouldTickSource 降频算一次
 * effectiveLevel，与上次结果不同或跨格时，再调
 * LightSources.remove / register。条件不满足时务必 remove，不要 register(0)。
 * 玩家手持发光物品不启用此条件。
 */
public final class LightConditions {
    private LightConditions() {
    }

    public static boolean isSubmerged(BlockGetter level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    /** waterSensitive 为 true 且在水里时返回 0（熄灭），否则原等级。 */
    public static int effectiveLevel(BlockGetter level, BlockPos pos,
                                     int baseLevel, boolean waterSensitive) {
        if (waterSensitive && isSubmerged(level, pos)) {
            return 0;
        }
        return Math.max(0, Math.min(15, baseLevel));
    }
}
