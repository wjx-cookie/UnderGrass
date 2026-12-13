package undergrass.config;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.Set;

public final class DoorRules {
    private DoorRules() {
    }

    /** 触发转换所需的点击次数。 */
    public static final int REQUIRED_CLICKS = 3;

    /** 每次超时减一并重新起算的间隔（真实时间，便于离线补算）。 */
    public static final long DECAY_PERIOD_MILLIS = 5L * 60L * 1000L;

    /** 三次点击的粒子数量梯度。 */
    public static final int[] PARTICLE_COUNTS = {8, 24, 64};

    /** 允许触发转换的维度：主世界与草下维度同一套机制，其余暂不开放。 */
    private static final ResourceKey<Level> UNDERGRASS = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("undergrass", "undergrass"));

    private static final Set<ResourceKey<Level>> ALLOWED_DIMENSIONS =
            Set.of(Level.OVERWORLD, UNDERGRASS);

    public static boolean isAllowed(Level level) {
        return ALLOWED_DIMENSIONS.contains(level.dimension());
    }
}
