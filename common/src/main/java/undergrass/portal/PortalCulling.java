package undergrass.portal;

import java.util.HashSet;
import java.util.Set;

/**
 * 视线剔除 + 脏标记，纯逻辑（只吃 int 坐标，由桥接层负责 BlockPos / ChunkPos 转换）。
 *
 * 从玩家眼睛出发、穿过 2×1 门格张成一个窄漏斗：漏斗外的区块既不进强加载票、
 * 也不进客户端那一层画面。门是固定 1 格宽 2 格高、四朝向，所以漏斗没有斜矩阵、
 * 没有缩放旋转，只是平移 + 转 90° 的倍数。
 */
public final class PortalCulling {
    private PortalCulling() {
    }

    /** 把区块坐标打包成一个 long，供集合去重；桥接层用 cx/cz 还原 ChunkPos。 */
    public static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public static int chunkX(long key) {
        return (int) (key >> 32);
    }

    public static int chunkZ(long key) {
        return (int) key;
    }

    /**
     * 漏斗覆盖的区块集合。入参仍是方块坐标（与桥接层的 BlockPos 一致），
     * 内部先折成区块坐标再走：radius / halo / spread 一律以**区块**为单位，
     * 否则 load_radius=2 只覆盖门旁 2 格、折 >>4 后几乎永远落在同一个区块。
     *
     * facing 为门板朝向序号（Direction.get3DData() 的 2D 顺序）：
     * 0=DOWN 1=UP 2=NORTH 3=SOUTH 4=WEST 5=EAST；本门只用 2~5。
     * 从玩家侧向门、再穿过门半径内，横向随距离线性张开；halo 是边缘余量，
     * 防止贴门斜看时门框边缘露出空洞。
     */
    public static Set<Long> funnel(int eyeX, int eyeZ, int doorX, int doorZ,
                                   int facing, int radius, int halo) {
        Set<Long> out = new HashSet<>();
        int stepX = switch (facing) {
            case 4 -> -1; // WEST
            case 5 -> 1;  // EAST
            default -> 0;
        };
        int stepZ = switch (facing) {
            case 2 -> -1; // NORTH
            case 3 -> 1;  // SOUTH
            default -> 0;
        };
        int sideX = stepZ;
        int sideZ = stepX;
        int doorCX = doorX >> 4;
        int doorCZ = doorZ >> 4;
        int dist = Math.abs(((eyeX >> 4) - doorCX) * stepX + ((eyeZ >> 4) - doorCZ) * stepZ);
        int reach = radius + halo;
        for (int d = -Math.min(dist, radius); d <= reach; d++) {
            int spread = halo + Math.max(0, d) / 2;
            int cx = doorCX + d * stepX;
            int cz = doorCZ + d * stepZ;
            for (int s = -spread; s <= spread; s++) {
                out.add(chunkKey(cx + s * sideX, cz + s * sideZ));
            }
        }
        return out;
    }

    /** 相机脏判定：跨格、转头、或漏斗集合变化都要重拍那一层小画面。 */
    public static boolean cameraDirty(int x, int y, int z, float yaw, float pitch,
                                      int lastX, int lastY, int lastZ,
                                      float lastYaw, float lastPitch) {
        if (x != lastX || y != lastY || z != lastZ) {
            return true;
        }
        return Math.abs(yaw - lastYaw) > 2.0F || Math.abs(pitch - lastPitch) > 2.0F;
    }

    /** 逐层衰减系数：越往里越小、越暗。门中门由历史快照截断，本批最多用到两层。 */
    public static float layerAttenuation(int layer) {
        return (float) Math.pow(0.72D, Math.max(0, layer));
    }
}
