package undergrass.portal.client;

import undergrass.portal.PortalCulling;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 绘制时的视线剔除，纯逻辑（只吃 double / int / 字符串，不碰 MC 客户端类）。
 * 从客户端同步缓存里拿到当前维度的所有门端点，按「背后剔除 + 距离 + 漏斗
 * + 单侧通行」收窄成这一帧真正要画的门；渲染器再把方块 AABB 交给原版
 * Frustum 做最后一道（它是真正的视锥剔除，背后的 quad 本来就进不了批次）。
 *
 * 2×1 门、四朝向、A↔B 唯一绑定，所以没有任意形状框架匹配、没有缩放旋转，
 * 也不做递归层规划——最终档只有一层实时窗口 + 门里那扇门的历史帧。
 */
public final class PortalViewState {
    /** 超过这个距离的门不画；同时把漏斗张开限制住。 */
    public static final int MAX_DISTANCE = 48;
    /** 视图集滞留：相机脏了也先复用旧集合，过了这个时间才重算（命中零开销）。 */
    public static final long VIEW_HOLD_MILLIS = 400L;

    private PortalViewState() {
    }

    public record View(String endKey, String otherKey, long packed, int facing,
                       int layer, float attenuation) {
    }

    public static List<View> compute(String dim, double camX, double camY, double camZ,
                                     float yaw, float pitch, int radius, int halo,
                                     int maxDistance,
                                     List<PortalClientState.Endpoint> endpoints) {
        List<View> out = new ArrayList<>();
        int eyeX = (int) Math.floor(camX);
        int eyeY = (int) Math.floor(camY);
        int eyeZ = (int) Math.floor(camZ);
        for (PortalClientState.Endpoint end : endpoints) {
            if (!end.dim().equals(dim)) {
                continue;
            }
            int doorX = packedX(end.packed());
            int doorY = packedY(end.packed());
            int doorZ = packedZ(end.packed());
            double dx = camX - (doorX + 0.5D);
            double dy = camY - (doorY + 1.0D);
            double dz = camZ - (doorZ + 0.5D);
            if (dx * dx + dy * dy + dz * dz > (double) maxDistance * maxDistance) {
                continue;
            }
            // 背后剔除：视线单位向量（与 Entity.getLookAngle 同一约定）点乘
            // 「玩家→门中心」，<=0 说明门在身后或正好侧后方，直接不进候选集。
            // 相机脏标记已包含转头（yaw/pitch 变化），所以转身会立刻重算。
            double yr = Math.toRadians(yaw);
            double pr = Math.toRadians(pitch);
            double lx = -Math.sin(yr) * Math.cos(pr);
            double ly = -Math.sin(pr);
            double lz = Math.cos(yr) * Math.cos(pr);
            if (lx * -dx + ly * -dy + lz * -dz <= 0.0D) {
                continue;
            }
            // 单侧通行：背板在 facing 所指那一侧，玩家站在那侧只看得见木板墙，
            // 不画窗口，也不开第二层画面。
            int stepX = end.facing() == 5 ? 1 : (end.facing() == 4 ? -1 : 0);
            int stepZ = end.facing() == 3 ? 1 : (end.facing() == 2 ? -1 : 0);
            if (dx * stepX + dz * stepZ > 0.0D) {
                continue;
            }
            Set<Long> funnel = PortalCulling.funnel(eyeX, eyeZ, doorX, doorZ,
                    end.facing(), radius, halo);
            if (!funnel.contains(PortalCulling.chunkKey(doorX >> 4, doorZ >> 4))) {
                continue;
            }
            out.add(new View(end.key(), end.otherKey(), end.packed(), end.facing(),
                    0, PortalCulling.layerAttenuation(0)));
        }
        return out;
    }

    /** 相机脏标记：跨格或转头才重算；静止时渲染器连剔除都跳过。 */
    public static boolean cameraDirty(int x, int y, int z, float yaw, float pitch,
                                      int lastX, int lastY, int lastZ,
                                      float lastYaw, float lastPitch) {
        return PortalCulling.cameraDirty(x, y, z, yaw, pitch, lastX, lastY, lastZ,
                lastYaw, lastPitch);
    }

    // BlockPos.asLong()：x 52 位有符号、y 12 位、z 38 位（1.21.1）
    private static int packedX(long packed) {
        return (int) (packed >> 38);
    }

    private static int packedY(long packed) {
        return (int) ((packed << 52) >> 52);
    }

    private static int packedZ(long packed) {
        return (int) ((packed << 26) >> 38);
    }

}
