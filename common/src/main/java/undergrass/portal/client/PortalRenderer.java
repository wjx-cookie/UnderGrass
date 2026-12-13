package undergrass.portal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import undergrass.config.PortalConfig;
import undergrass.portal.PortalCulling;

import java.util.List;

/**
 * 门面渲染：单层实时窗口 + 门里那扇门的历史帧。
 *
 * 一帧里只做三件事：从纯逻辑缓存拿可见门（视锥 + 距离 + 漏斗剔除）、
 * 取已经上传好的离屏纹理、把 quad 交给原版 MultiBufferSource 按 RenderType 批处理。
 * 不自建 RenderTarget 去渲染第二个世界，不写自定义 GLSL，也不做递归层规划。
 *
 * UV 用「屏幕坐标对齐推导」：按相机相对门平面的横移 / 俯仰把纹理 UV 平移，
 * 于是照片跟着视角对上有视差，而不是墙上贴一张死图。真正的 gl_FragCoord
 * 屏幕采样需要自定义 shader，留作后续升级，本批不引入。
 */
public final class PortalRenderer {
    private static final int FULL_LIGHT = 0xF000F0;
    private static final float EPS = 0.008F;

    private static List<PortalViewState.View> cachedViews = List.of();
    private static int lastX = Integer.MIN_VALUE;
    private static int lastY;
    private static int lastZ;
    private static float lastYaw;
    private static float lastPitch;
    private static long lastVersion = -1L;
    private static long lastComputeMillis;

    private PortalRenderer() {
    }

    /**
     * 两端客户端钩子都调这里。pose 不含相机平移，顶点统一用世界坐标，
     * 所以自己 translate(-camera)。
     */
    public static void render(Minecraft client, PoseStack pose, MultiBufferSource buffers,
                              CameraView camera, Frustum frustum) {
        if (client.level == null || !PortalClientState.immersive()) {
            return;
        }
        String dim = client.level.dimension().toString();
        Vec3 pos = camera.position();
        int cx = (int) Math.floor(pos.x);
        int cy = (int) Math.floor(pos.y);
        int cz = (int) Math.floor(pos.z);
        long version = PortalClientState.version();
        boolean versionChanged = lastVersion != version;
        boolean cameraChanged = PortalViewState.cameraDirty(cx, cy, cz, camera.yaw(), camera.pitch(),
                lastX, lastY, lastZ, lastYaw, lastPitch);
        long now = System.currentTimeMillis();
        // 版本变化立刻重算；相机变化先吃滞留缓存，过了窗口再重算。
        // 绘制时 frustum.isVisible 仍在，所以短暂复用旧集合不会画出身后的门。
        PortalConfig config = PortalConfig.get();
        if (versionChanged || (cameraChanged
                && now - lastComputeMillis >= config.viewHoldMillis)) {
            cachedViews = PortalViewState.compute(dim, pos.x, pos.y, pos.z,
                    camera.yaw(), camera.pitch(), config.loadRadius, config.halo,
                    config.viewDistance, PortalClientState.endpoints());
            lastX = cx;
            lastY = cy;
            lastZ = cz;
            lastYaw = camera.yaw();
            lastPitch = camera.pitch();
            lastVersion = version;
            lastComputeMillis = now;
        }
        if (cachedViews.isEmpty()) {
            return;
        }

        pose.pushPose();
        pose.translate(-pos.x, -pos.y, -pos.z);
        Matrix4f matrix = pose.last().pose();
        int width = PortalClientState.width();
        int height = PortalClientState.height();
        for (PortalViewState.View view : cachedViews) {
            BlockPos lower = BlockPos.of(view.packed());
            // 原版视锥的最后一道剔除，传世界坐标 AABB。
            AABB bounds = new AABB(lower.getX(), lower.getY(), lower.getZ(),
                    lower.getX() + 1.0D, lower.getY() + 2.0D, lower.getZ() + 1.0D);
            if (frustum != null && !frustum.isVisible(bounds)) {
                continue;
            }
            ResourceLocation live = PortalTextureBank.textureFor(view.endKey(),
                    PortalClientState.liveFor(view.endKey()), width, height);
            if (live == null) {
                continue; // 没有实时帧：保留木板墙，不画窗口
            }
            float[] shift = drawPlane(buffers.getBuffer(RenderType.textSeeThrough(live)),
                    matrix, lower, view.facing(), pos, camera.pitch(),
                    1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F);

            // 门中门：画面里那扇对门贴它自己的「上次拍的图」，不递归、不衰减层数。
            if (PortalClientState.doorInDoorSnapshots()) {
                ResourceLocation history = PortalTextureBank.textureFor(
                        "history:" + view.otherKey(), PortalClientState.historyFor(view.otherKey()),
                        width, height);
                if (history != null) {
                    // 小门是更深的一层：视差只取主窗口的一部分，再叠加
                    // 「当前相机 − 拍摄位姿」的差，把历史帧拉回当前视角。
                    float[] capturePose = PortalClientState.historyPose(view.otherKey());
                    float yawDelta = capturePose == null ? 0.0F
                            : clamp(wrapDegrees(camera.yaw() - capturePose[0]) / 180.0F, -0.4F, 0.4F);
                    float pitchDelta = capturePose == null ? 0.0F
                            : clamp((camera.pitch() - capturePose[1]) / 90.0F, -0.4F, 0.4F);
                    float innerU = clamp((shift[0] + yawDelta) * config.innerParallax, -0.3F, 0.3F);
                    float innerV = clamp((shift[1] + pitchDelta) * config.innerParallax, -0.3F, 0.3F);
                    float atten = config.layerAttenuation;
                    drawInner(buffers.getBuffer(RenderType.textSeeThrough(history)), matrix,
                            lower, view.facing(), config.innerQuadScale, atten, innerU, innerV);
                }
            }
        }
        pose.popPose();
    }

    /** 两端把 Camera 的这几个值塞进来，避免 common 依赖具体事件类型。 */
    public record CameraView(Vec3 position, float yaw, float pitch) {
    }

    /** 主窗口：覆盖整个 1×2 门格，UV 随相机横移 / 俯仰平移产生视差。 */
    private static float[] drawPlane(VertexConsumer vc, Matrix4f matrix, BlockPos lower,
                                     int facing, Vec3 cam, float pitch,
                                     float r, float g, float b, float u0, float v0, float span) {
        Direction dir = Direction.from3DDataValue(facing);
        double rightX = -dir.getStepZ();
        double rightZ = dir.getStepX();
        double dx = cam.x - (lower.getX() + 0.5D);
        double dz = cam.z - (lower.getZ() + 0.5D);
        double lateral = dx * rightX + dz * rightZ;
        double depth = Math.abs(dx * dir.getStepX() + dz * dir.getStepZ()) + 1.0D;
        float uShift = clamp((float) (lateral / (depth * 2.0D)), -0.3F, 0.3F);
        float vShift = clamp((float) ((cam.y - (lower.getY() + 1.0D)) / 12.0D + pitch / 180.0F),
                -0.25F, 0.25F);
        quad(vc, matrix, lower, facing, EPS,
                0.0F, 1.0F, 0.0F, 1.0F,           // 铺满整个 1×2 门格
                u0 + uShift, u0 + span + uShift, v0 + vShift, v0 + span + vShift,
                r, g, b, 1.0F);
        return new float[]{uShift, vShift};
    }

    /** 画面里那扇小门：居中缩到约 0.28×0.56，UV 带视差与位姿校正，亮度按第二层衰减。 */
    private static void drawInner(VertexConsumer vc, Matrix4f matrix, BlockPos lower,
                                  int facing, float halfSize, float atten,
                                  float uShift, float vShift) {
        float lo = 0.5F - halfSize;
        float hi = 0.5F + halfSize;
        quad(vc, matrix, lower, facing, EPS * 1.5F,
                lo, hi, lo, hi,
                uShift, 1.0F + uShift, vShift, 1.0F + vShift,
                atten, atten, atten, 1.0F);
    }

    /**
     * 在背板平面朝门格中心偏一点点画 quad。minU/maxU 是门格横向比例，
     * minV/maxV 是纵向比例（×2 格高）；tu/tv 是纹理 UV。
     */
    private static void quad(VertexConsumer vc, Matrix4f matrix, BlockPos lower, int facing,
                             float eps,
                             float minU, float maxU, float minV, float maxV,
                             float tu0, float tu1, float tv0, float tv1,
                             float r, float g, float b, float a) {
        int x = lower.getX();
        int y = lower.getY();
        int z = lower.getZ();
        float y0 = y + 2.0F * minV + 0.01F;
        float y1 = y + 2.0F * maxV - 0.01F;
        float planeLow, planeHigh, axisLow, axisHigh;
        switch (facing) {
            case 2 -> { // NORTH：背板在 z + 1/16
                planeLow = z + 0.0625F + eps;
                planeHigh = planeLow;
                axisLow = x + minU;
                axisHigh = x + maxU;
            }
            case 3 -> { // SOUTH：背板在 z + 15/16
                planeLow = z + 0.9375F - eps;
                planeHigh = planeLow;
                axisLow = x + minU;
                axisHigh = x + maxU;
            }
            case 4 -> { // WEST：背板在 x + 1/16
                planeLow = x + 0.0625F + eps;
                planeHigh = planeLow;
                axisLow = z + minU;
                axisHigh = z + maxU;
            }
            default -> { // EAST：背板在 x + 15/16
                planeLow = x + 0.9375F - eps;
                planeHigh = planeLow;
                axisLow = z + minU;
                axisHigh = z + maxU;
            }
        }
        // 底左 → 底右 → 顶右 → 顶左；textSeeThrough 不剔背面，朝向无所谓。
        if (facing == 4 || facing == 5) {
            vertex(vc, matrix, planeLow, y0, axisLow, tu0, tv1, r, g, b, a);
            vertex(vc, matrix, planeHigh, y0, axisHigh, tu1, tv1, r, g, b, a);
            vertex(vc, matrix, planeHigh, y1, axisHigh, tu1, tv0, r, g, b, a);
            vertex(vc, matrix, planeLow, y1, axisLow, tu0, tv0, r, g, b, a);
        } else {
            vertex(vc, matrix, axisLow, y0, planeLow, tu0, tv1, r, g, b, a);
            vertex(vc, matrix, axisHigh, y0, planeHigh, tu1, tv1, r, g, b, a);
            vertex(vc, matrix, axisHigh, y1, planeHigh, tu1, tv0, r, g, b, a);
            vertex(vc, matrix, axisLow, y1, planeLow, tu0, tv0, r, g, b, a);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix,
                               float x, float y, float z, float u, float v,
                               float r, float g, float b, float a) {
        vc.addVertex(matrix, x, y, z)
                .setUv(u, v)
                .setColor(r, g, b, a)
                .setLight(FULL_LIGHT);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 把角度差归一到 (-180, 180]，避免 359°→0° 被当成一次大转头。 */
    private static float wrapDegrees(float deg) {
        float d = (deg + 180.0F) % 360.0F;
        if (d < 0.0F) {
            d += 360.0F;
        }
        return d - 180.0F;
    }
}
