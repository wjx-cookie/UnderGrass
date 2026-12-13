package undergrass.portal.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 「已经拍好的那一层画面」的离屏纹理目标。
 *
 * 帧由服务端低频下发（对面只加载不走时刻表，所以一张图可以跨帧复用），
 * 客户端把它上传成一张 DynamicTexture 并注册到 TextureManager；渲染器用
 * RenderType.textSeeThrough(这个 id) 采样，不需要自建 RenderTarget 去把
 * 第二个世界再渲一遍——那正是「不走时刻表」省掉的最大一块开销。
 *
 * 按门 key 缓存，只有同步包版本变化或帧内容变化才重建，静止时零上传。
 */
public final class PortalTextureBank {
    private record Entry(ResourceLocation loc, DynamicTexture texture,
                         NativeImage image, long version, int hash) {
    }

    private static final Map<String, Entry> ENTRIES = new HashMap<>();
    private static final AtomicInteger SEQ = new AtomicInteger();

    private PortalTextureBank() {
    }

    /** 返回可交给 RenderType 的纹理 id；帧缺失或尺寸不符返回 null（回退木板墙）。 */
    public static ResourceLocation textureFor(String endKey, byte[] rgba,
                                              int width, int height, long version) {
        if (rgba == null || width <= 0 || height <= 0 || rgba.length < width * height * 4) {
            return null;
        }
        int hash = java.util.Arrays.hashCode(rgba);
        Entry old = ENTRIES.get(endKey);
        if (old != null && old.version() == version && old.hash() == hash) {
            return old.loc();
        }
        NativeImage image;
        ResourceLocation loc;
        DynamicTexture texture;
        if (old != null) {
            // 帧变化只重写像素再上传，绝不新建纹理 id —— 实时帧是低频刷新的，
            // 每次都注册新 id 会让 TextureManager 里的条目单调增长。
            image = old.image();
            loc = old.loc();
            texture = old.texture();
        } else {
            image = new NativeImage(width, height, false);
            texture = new DynamicTexture(image);
            loc = ResourceLocation.fromNamespaceAndPath("undergrass",
                    "portal_frame/" + Integer.toHexString(SEQ.incrementAndGet()));
            Minecraft.getInstance().getTextureManager().register(loc, texture);
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = (y * width + x) * 4;
                int r = rgba[i] & 255;
                int g = rgba[i + 1] & 255;
                int b = rgba[i + 2] & 255;
                int a = rgba[i + 3] & 255;
                // NativeImage 用 ABGR 打包，帧是 RGBA 顺序。
                image.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
            }
        }
        texture.upload();
        ENTRIES.put(endKey, new Entry(loc, texture, image, version, hash));
        return loc;
    }

    /** 退出存档 / 切换世界时清掉，避免纹理常驻。 */
    public static void clear() {
        for (Entry entry : ENTRIES.values()) {
            entry.texture().close();
        }
        ENTRIES.clear();
    }
}
