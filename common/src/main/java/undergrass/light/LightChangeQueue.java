package undergrass.light;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 批处理窗口：4~5 tick 统一提交一次，避免每 tick 都惊动光照引擎。 */
public final class LightChangeQueue {
    private final int windowTicks;
    private int ticks;
    private final Set<ChunkRequest> replay = ConcurrentHashMap.newKeySet();

    public LightChangeQueue(int windowTicks) {
        this.windowTicks = windowTicks;
    }

    /** 每个服务端 tick 调一次；返回是否到达提交窗口。 */
    public boolean tick() {
        ticks++;
        if (ticks >= windowTicks) {
            ticks = 0;
            return true;
        }
        return false;
    }

    /** 区块加载时请求按表重放一遍；可从光照线程调用。 */
    public void requestChunk(String levelKey, int x, int z) {
        if (levelKey != null) {
            replay.add(new ChunkRequest(levelKey, x, z));
        }
    }

    /**
     * 快照后只移除快照内的项：若光照线程在快照与清理之间又加了请求，
     * 它会留到下一窗口，不会被一次 clear 吞掉。
     */
    public Set<ChunkRequest> drainChunks() {
        if (replay.isEmpty()) {
            return Set.of(); // 绝大多数窗口没有任何区块请求，不分配集合
        }
        Set<ChunkRequest> out = new HashSet<>(replay);
        replay.removeAll(out);
        return out;
    }
}
