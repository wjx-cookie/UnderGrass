package undergrass.pollen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import undergrass.registry.UGRegistries;

/** 花粉方块四种交互场合共用的尘埃扬起：破坏、装走、放下、在上面跳/落。 */
public final class PollenDustFx {
    private PollenDustFx() {
    }

    /** 服务端发一批尘埃；客户端侧不做事（环境常驻飘尘已撤）。 */
    public static void burst(Level level, BlockPos pos, int count, double spread, double yOffset) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(UGRegistries.POLLEN_DUST.get(),
                pos.getX() + 0.5D, pos.getY() + yOffset, pos.getZ() + 0.5D,
                count, spread, spread * 0.6D, spread, 0.01D);
    }
}
