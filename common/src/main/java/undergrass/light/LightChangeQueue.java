package undergrass.light;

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

    /** 区块加载时请求按表重放一遍。 */
    public void requestChunk(int x, int z) {
        replay.add(new ChunkRequest(x, z));
    }

    public Set<ChunkRequest> drainChunks() {
        Set<ChunkRequest> out = Set.copyOf(replay);
        replay.clear();
        return out;
    }
}
