package undergrass.portal.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import undergrass.config.PortalConfig;
import undergrass.portal.PortalEnd;

/**
 * 「上次拍的图」的数据层：离开 / 穿越一扇门时，把它对面漏斗里那片静态布景
 * 采成一张门框级小图（RGBA），绑在这扇门上，随绑定数据落盘、随同步包下发。
 *
 * 因为对面不走时刻表，这张图可以跨帧、跨会话复用；只在「跨过门 / 离开该门」
 * 时重拍覆盖，脏标记极稀疏。门中门贴的就是它，不再开第二层窗口、不递归。
 */
public final class PortalSnapshot {
    private PortalSnapshot() {
    }

    public static byte[] capture(ServerLevel level, PortalEnd end) {
        PortalConfig config = PortalConfig.get();
        int w = config.snapshotWidth;
        int h = config.snapshotHeight;
        byte[] rgba = new byte[w * h * 4];
        Direction facing = Direction.from3DDataValue(end.facing());
        int stepX = facing.getStepX();
        int stepZ = facing.getStepZ();
        int sideX = facing.getStepZ();
        int sideZ = facing.getStepX();
        BlockPos lower = BlockPos.of(end.packed());
        int doorX = lower.getX();
        int doorY = lower.getY();
        int doorZ = lower.getZ();

        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                int depth = 1 + px / Math.max(1, w / 4);
                int spread = px - w / 2;
                int rise = py / Math.max(1, h / 8) - 1;
                BlockPos at = new BlockPos(
                        doorX + stepX * depth + sideX * spread,
                        doorY + rise,
                        doorZ + stepZ * depth + sideZ * spread);
                BlockState state = level.getBlockState(at);
                int rgb = skyColor(py, h);
                if (!state.isAir()) {
                    MapColor color = state.getMapColor(level, at);
                    if (color != null) {
                        rgb = color.col;
                        int light = state.getLightEmission();
                        rgb = brighten(rgb, light);
                    }
                }
                int i = (py * w + px) * 4;
                rgba[i] = (byte) (rgb >> 16);
                rgba[i + 1] = (byte) (rgb >> 8);
                rgba[i + 2] = (byte) rgb;
                rgba[i + 3] = (byte) 255;
            }
        }
        return rgba;
    }

    private static int skyColor(int py, int h) {
        float t = h <= 1 ? 0.0F : (float) py / (h - 1);
        int r = (int) (96 + 60 * t);
        int g = (int) (140 + 60 * t);
        int b = (int) (200 + 40 * t);
        return (r << 16) | (g << 8) | b;
    }

    private static int brighten(int rgb, int light) {
        float f = 1.0F + Math.min(15, light) * 0.04F;
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }
}
