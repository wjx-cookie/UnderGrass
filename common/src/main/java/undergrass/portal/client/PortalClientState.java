package undergrass.portal.client;

import undergrass.portal.net.PortalSyncPayload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端侧的门数据缓存：绑定端点、每扇门一张「上次拍的图」、以及低频刷新的
 * 实时层帧。随同步包整体替换，纯逻辑 + 并发安全，不碰 MC 内部类。
 *
 * 渲染器只从这里取数据：第一层窗口贴 live，门里那扇对门贴 history；
 * 没有 history 就回退到木板墙（不画子画面）。
 */
public final class PortalClientState {
    /** 同步包里的一扇门：含维度、打包坐标、朝向，以及对面那扇门的 key。 */
    public record Endpoint(String key, String otherKey, String dim, long packed, int facing) {
    }

    private static final Map<String, byte[]> HISTORY = new ConcurrentHashMap<>();
    private static final Map<String, byte[]> LIVE = new ConcurrentHashMap<>();
    private static final Map<String, Long> TIMES = new ConcurrentHashMap<>();
    /** 每帧拍摄时的 yaw/pitch，供渲染层做「当前相机 − 拍摄位姿」的 UV 校正。 */
    private static final Map<String, float[]> HISTORY_POSE = new ConcurrentHashMap<>();
    private static final Map<String, float[]> LIVE_POSE = new ConcurrentHashMap<>();
    private static final AtomicLong VERSION = new AtomicLong();
    private static volatile List<Endpoint> endpoints = List.of();
    private static volatile boolean immersive;
    private static volatile boolean doorInDoorSnapshots;
    private static volatile int width = 16;
    private static volatile int height = 32;

    private PortalClientState() {
    }

    public static void accept(PortalSyncPayload payload) {
        boolean wasImmersive = immersive;
        boolean wasSnapshots = doorInDoorSnapshots;
        int wasWidth = width;
        int wasHeight = height;
        List<Endpoint> before = endpoints;
        immersive = payload.immersive();
        doorInDoorSnapshots = payload.doorInDoorSnapshots();
        // 包内尺寸也钳一次：坏包/第三方改包不能让 frameBytes 溢出、
        // 更不能让 PortalTextureBank 拿着巨大 width/height 去 new NativeImage。
        width = clamp(payload.width(), 8, 64);
        height = clamp(payload.height(), 8, 128);
        HISTORY.clear();
        LIVE.clear();
        TIMES.clear();
        HISTORY_POSE.clear();
        LIVE_POSE.clear();
        List<Endpoint> list = new ArrayList<>();
        Set<String> textureKeys = new HashSet<>();
        int frameBytes = width * height * 4;
        // 上限跟着包内尺寸算，不读客户端本地 config（专用服下两份配置可能不同）。
        int maxBytes = frameBytes + 16;
        for (PortalSyncPayload.PairData pair : payload.pairs()) {
            String a = pair.aKey();
            String b = pair.bKey();
            list.add(new Endpoint(a, b, dimOf(a), packedOf(a), facingOf(a)));
            list.add(new Endpoint(b, a, dimOf(b), packedOf(b), facingOf(b)));
            // 坏帧 / 改了快照尺寸后的旧帧直接忽略，回退木板墙，不让纹理写越界。
            if (valid(pair.aSnapshot(), frameBytes, maxBytes)) {
                HISTORY.put(a, pair.aSnapshot());
                TIMES.put(a, pair.aTime());
                HISTORY_POSE.put(a, new float[]{pair.aYaw(), pair.aPitch()});
            }
            if (valid(pair.bSnapshot(), frameBytes, maxBytes)) {
                HISTORY.put(b, pair.bSnapshot());
                TIMES.put(b, pair.bTime());
                HISTORY_POSE.put(b, new float[]{pair.bYaw(), pair.bPitch()});
            }
            if (valid(pair.aLive(), frameBytes, maxBytes)) {
                LIVE.put(a, pair.aLive());
                LIVE_POSE.put(a, new float[]{pair.aLiveYaw(), pair.aLivePitch()});
            }
            if (valid(pair.bLive(), frameBytes, maxBytes)) {
                LIVE.put(b, pair.bLive());
                LIVE_POSE.put(b, new float[]{pair.bLiveYaw(), pair.bLivePitch()});
            }
            textureKeys.add(a);
            textureKeys.add(b);
            textureKeys.add("history:" + a);
            textureKeys.add("history:" + b);
        }
        List<Endpoint> after = List.copyOf(list);
        endpoints = after;
        PortalTextureBank.prune(textureKeys);
        // 视图集只依赖端点与开关：实时帧内容刷新不升版本，别把绘制时的视线
        // 剔除滞留窗口白白冲掉。纹理上传则由内容哈希单独兜住。
        if (wasImmersive != immersive || wasSnapshots != doorInDoorSnapshots
                || wasWidth != width || wasHeight != height || !before.equals(after)) {
            VERSION.incrementAndGet();
        }
    }

    private static boolean valid(byte[] frame, int frameBytes, int maxBytes) {
        return frameBytes > 0 && frameBytes <= maxBytes && frame.length == frameBytes;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 门中门用：没有历史快照时返回 null，由渲染层回退。 */
    public static byte[] historyFor(String endKey) {
        return HISTORY.get(endKey);
    }

    /** 第一层实时窗口用；没有帧时返回 null。 */
    public static byte[] liveFor(String endKey) {
        return LIVE.get(endKey);
    }

    /** 拍摄位姿 {yaw, pitch}；没有帧时返回 null。 */
    public static float[] historyPose(String endKey) {
        return HISTORY_POSE.get(endKey);
    }

    public static float[] livePose(String endKey) {
        return LIVE_POSE.get(endKey);
    }

    public static long snapshotTime(String endKey) {
        Long t = TIMES.get(endKey);
        return t == null ? 0L : t;
    }

    public static List<Endpoint> endpoints() {
        return endpoints;
    }

    public static boolean immersive() {
        return immersive;
    }

    public static boolean doorInDoorSnapshots() {
        return doorInDoorSnapshots;
    }

    public static int width() {
        return width;
    }

    public static int height() {
        return height;
    }

    /** 缓存整体替换才 +1，客户端据此判断离屏照片要不要重拍。 */
    public static long version() {
        return VERSION.get();
    }

    private static String dimOf(String key) {
        int i = key.indexOf('|');
        return i < 0 ? "" : key.substring(0, i);
    }

    private static long packedOf(String key) {
        String[] p = key.split("\\|", -1);
        try {
            return p.length > 1 ? Long.parseLong(p[1]) : 0L;
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static int facingOf(String key) {
        String[] p = key.split("\\|", -1);
        try {
            return p.length > 2 ? Integer.parseInt(p[2]) : 2;
        } catch (NumberFormatException e) {
            return 2;
        }
    }
}
