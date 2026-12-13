package undergrass.portal.client;

import undergrass.portal.net.PortalSyncPayload;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端侧的门数据缓存：每扇门一张「上次拍的图」，随同步包整体替换。
 * 纯逻辑 + 并发安全，不碰 MC 内部类；渲染钩子下一批从这里取 snapshotFor()。
 */
public final class PortalClientState {
    private static final Map<String, byte[]> SNAPSHOTS = new ConcurrentHashMap<>();
    private static final Map<String, Long> TIMES = new ConcurrentHashMap<>();
    private static final AtomicLong VERSION = new AtomicLong();
    private static volatile boolean immersive;
    private static volatile boolean doorInDoorSnapshots;
    private static volatile int width = 16;
    private static volatile int height = 32;

    private PortalClientState() {
    }

    public static void accept(PortalSyncPayload payload) {
        immersive = payload.immersive();
        doorInDoorSnapshots = payload.doorInDoorSnapshots();
        width = payload.width();
        height = payload.height();
        SNAPSHOTS.clear();
        TIMES.clear();
        for (PortalSyncPayload.PairData pair : payload.pairs()) {
            if (pair.aSnapshot().length > 0) {
                SNAPSHOTS.put(pair.aKey(), pair.aSnapshot());
                TIMES.put(pair.aKey(), pair.aTime());
            }
            if (pair.bSnapshot().length > 0) {
                SNAPSHOTS.put(pair.bKey(), pair.bSnapshot());
                TIMES.put(pair.bKey(), pair.bTime());
            }
        }
        VERSION.incrementAndGet();
    }

    /** 门中门用：没有历史快照时返回 null，由渲染层回退到木板墙。 */
    public static byte[] snapshotFor(String endKey) {
        return SNAPSHOTS.get(endKey);
    }

    public static long snapshotTime(String endKey) {
        Long t = TIMES.get(endKey);
        return t == null ? 0L : t;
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
}
