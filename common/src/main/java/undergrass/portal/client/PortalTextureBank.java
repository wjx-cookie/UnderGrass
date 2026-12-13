package undergrass.portal.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 「已经拍好的那一层画面」的离屏纹理目标。
 *
 * 帧由服务端低频下发（对面只加载不走时刻表，所以一张图可以跨帧复用），
 * 客户端把它上传成一张 DynamicTexture 并注册到 TextureManager；渲染器用
 * RenderType.textSeeThrough(这个 id) 采样，不需要自建 RenderTarget 去把
 * 第二个世界再渲一遍——那正是「不走时刻表」省掉的最大一块开销。
 *
 * 按门 key 缓存，命中只看帧内容哈希 + 尺寸：同步包版本变化本身不重传纹理，
 * 内容没变就一次 upload 都不做。改配置导致尺寸变化时才换一张新 id。
 */
public final class PortalTextureBank {
    private record Entry(ResourceLocation loc, DynamicTexture texture,
                         NativeImage image, int width, int height, int hash) {
    }

    /** prune() 在网络线程（接同步包）跑，textureFor() 在渲染线程跑，必须并发安全。 */
    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
    private static final AtomicInteger SEQ = new AtomicInteger();

    private PortalTextureBank() {
    }

    /** 返回可交给 RenderType 的纹理 id；帧缺失或尺寸不符返回 null（回退木板墙）。 */
    public static ResourceLocation textureFor(String endKey, byte[] rgba, int width, int height) {
        if (rgba == null || width <= 0 || height <= 0 || rgba.length != width * height * 4) {
            return null;
        }
        int hash = java.util.Arrays.hashCode(rgba);
        Entry old = ENTRIES.get(endKey);
        if (old != null && old.hash() == hash && old.width() == width && old.height() == height) {
            return old.loc(); // 内容没变：同步包再来也不重写像素、不 upload
        }
        if (old != null && (old.width() != width || old.height() != height)) {
            old.texture().close();
            ENTRIES.remove(endKey);
            old = null; // 改了快照尺寸：换一张新 id，旧图释放
        }
        DynamicTexture texture;
        NativeImage image;
        ResourceLocation loc;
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
        ENTRIES.put(endKey, new Entry(loc, texture, image, width, height, hash));
        return loc;
    }

    /** 解绑 / 整包替换后清掉不再有端点的纹理，避免 TextureManager 常驻。 */
    public static void prune(Set<String> keys) {
        ENTRIES.entrySet().removeIf(entry -> {
            if (keys.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().texture().close();
            return true;
        });
    }

    /** 退出存档 / 切换世界时清掉，避免纹理常驻。 */
    public static void clear() {
        for (Entry entry : ENTRIES.values()) {
            entry.texture().close();
        }
        ENTRIES.clear();
    }
}
