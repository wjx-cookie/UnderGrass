package undergrass.pollen;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import undergrass.registry.UGRegistries;

/** 花粉方块四种交互场合的花粉尘埃：场合参数一处定义，两端客户端按此调运动。 */
public final class PollenDustFx {
    private PollenDustFx() {
    }

    /** 每种场合一套表现：数量、扩散、起扬高度、初速、寿命、重力、上扬、横漂、收缩起点。 */
    public enum Mode {
        // 花粉整块消失：最大一次扬散，飘得久、散得开
        BREAK(16, 0.35D, 0.40D, 0.035D, 100, 0.00020F, 0.014D, 0.0009D, 0.65F),
        // 被玻璃瓶收走：向中心收拢并上飘，短促、横漂很小
        BOTTLE(10, 0.22D, 0.30D, 0.020D, 60, 0.00010F, 0.020D, 0.0004D, 0.55F),
        // 花粉瓶倒出：从高处向下沉降，初速向下、重力稍大
        POUR(10, 0.26D, 0.60D, 0.025D, 55, 0.00035F, -0.006D, 0.0005D, 0.60F),
        // 踩踏扬尘：贴表面横扑、上扬弱横漂强、散得最快
        STEP(8, 0.30D, 0.22D, 0.030D, 45, 0.00025F, 0.004D, 0.0011D, 0.70F);

        public final int count;
        public final double spread;
        public final double yOffset;
        public final double maxSpeed;
        public final int lifetime;
        public final float gravity;
        public final double lift;
        public final double drift;
        public final float shrinkStart;

        Mode(int count, double spread, double yOffset, double maxSpeed,
             int lifetime, float gravity, double lift, double drift, float shrinkStart) {
            this.count = count;
            this.spread = spread;
            this.yOffset = yOffset;
            this.maxSpeed = maxSpeed;
            this.lifetime = lifetime;
            this.gravity = gravity;
            this.lift = lift;
            this.drift = drift;
            this.shrinkStart = shrinkStart;
        }

        public RegistrySupplier<SimpleParticleType> type() {
            return switch (this) {
                case BREAK -> UGRegistries.POLLEN_DUST;
                case BOTTLE -> UGRegistries.POLLEN_DUST_BOTTLE;
                case POUR -> UGRegistries.POLLEN_DUST_POUR;
                case STEP -> UGRegistries.POLLEN_DUST_STEP;
            };
        }
    }

    /** 用场合默认数量。 */
    public static void burst(Level level, BlockPos pos, Mode mode) {
        burst(level, pos, mode, mode.count);
    }

    /** 覆盖数量（例：stepOn 走动只要零星两粒，fallOn 落回用默认八粒）。 */
    public static void burst(Level level, BlockPos pos, Mode mode, int count) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(mode.type().get(),
                pos.getX() + 0.5D, pos.getY() + mode.yOffset, pos.getZ() + 0.5D,
                count, mode.spread, mode.spread * 0.6D, mode.spread, mode.maxSpeed);
    }
}
