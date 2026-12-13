package undergrass.portal.bridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import undergrass.config.PortalConfig;
import undergrass.portal.PortalEnd;
import undergrass.portal.PortalFrame;

/**
 * 「上次拍的图」的数据层：离开 / 穿越一扇门时，把它对面漏斗里那片静态布景
 * 采成一张门框级小图（RGBA），绑在这扇门上，随绑定数据落盘、随同步包下发。
 *
 * 对面不走时刻表，所以这张图可以跨帧、跨会话复用；只在「跨过门 / 离开该门」
 * 时重拍覆盖。采样时带上观看者的横向偏移与俯仰，并让远处列比近处列偏移更多
 * （深度视差）；拍摄位姿 yaw/pitch 一并存进 PortalFrame，客户端用「当前相机 −
 * 拍摄位姿」把 UV 平移回去，于是门里那扇小门的视角是对得上的，不是固定死图。
 */
public final class PortalSnapshot {
    private PortalSnapshot() {
    }

    /** 观看者相对门中心的位姿：lateral 沿门的右轴，lift 是竖直偏移。 */
    public record Viewer(float yaw, float pitch, double lateral, double lift) {
        public static final Viewer ZERO = new Viewer(0.0F, 0.0F, 0.0D, 0.0D);

        public static Viewer of(ServerPlayer player, PortalEnd end) {
            BlockPos lower = BlockPos.of(end.packed());
            Direction facing = Direction.from3DDataValue(end.facing());
            double dx = player.getX() - (lower.getX() + 0.5D);
            double dz = player.getZ() - (lower.getZ() + 0.5D);
            double lateral = dx * -facing.getStepZ() + dz * facing.getStepX();
            double lift = player.getEyeY() - (lower.getY() + 1.0D);
            return new Viewer(player.getYRot(), player.getXRot(), lateral, lift);
        }
    }

    public static PortalFrame capture(ServerLevel level, PortalEnd end, Viewer viewer) {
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
                // 深度视差：观看者横移 / 抬眼时，远处列比近处列偏移更多。
                double parallax = depth / 3.0D;
                int spread = (int) Math.round((px - w / 2.0D) * 0.5D
                        + viewer.lateral() * parallax);
                int rise = (int) Math.round(py / (double) Math.max(1, h / 8) - 1.0D
                        + viewer.lift() * parallax * 0.5D
                        - viewer.pitch() / 90.0D);
                BlockPos at = new BlockPos(
                        doorX + stepX * depth + sideX * spread,
                        doorY + rise,
                        doorZ + stepZ * depth + sideZ * spread);
                BlockState state = level.getBlockState(at);
                int rgb = skyColor(py, h);
                if (!state.isAir()) {
                    MapColor color = state.getMapColor(level, at);
                    if (color != null) {
                        rgb = brighten(color.col, state.getLightEmission());
                    }
                }
                int i = (py * w + px) * 4;
                rgba[i] = (byte) (rgb >> 16);
                rgba[i + 1] = (byte) (rgb >> 8);
                rgba[i + 2] = (byte) rgb;
                rgba[i + 3] = (byte) 255;
            }
        }
        return new PortalFrame(rgba, viewer.yaw(), viewer.pitch());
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
