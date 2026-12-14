package undergrass.light;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 静态真光照门面：把源登记、聚合、发射表、批处理窗口串成一条链。
 * 外部（桥接层、花粉精灵）只用 register/remove/tick/flush 四个动作。
 * 纯 Java，零 net.minecraft 依赖。
 */
public final class LightSources {
    public static final int MERGE_RADIUS = 2;
    public static final int SPLIT_RADIUS = MERGE_RADIUS + 2;   // 迟滞：散到 R+2 才拆
    public static final int MIN_SOURCES = 4;                     // 半径 R 内达到 N 只才合
    public static final int WINDOW_TICKS = 4;                   // 批处理窗口 4~5 tick

    private static final SourceLedger LEDGER = new SourceLedger();
    private static final LightAggregator AGGREGATOR =
            new LightAggregator(MERGE_RADIUS, SPLIT_RADIUS, MIN_SOURCES);
    private static final VirtualLightTable TABLE = new VirtualLightTable();
    private static final LightChangeQueue QUEUE = new LightChangeQueue(WINDOW_TICKS);

    private LightSources() {
    }

    /** 实体登记自己占的格 / 跨格移动；等级固定 0~15。 */
    public static void register(String levelKey, long sourceId, long packed,
                                int x, int y, int z, int level) {
        LEDGER.put(levelKey, sourceId, packed, x, y, z, Math.max(0, Math.min(15, level)));
    }

    /** 实体 remove / 跨维度 / 区块卸载：撤表项，差异在下个窗口触发撤销。 */
    public static void remove(String levelKey, long sourceId) {
        LEDGER.remove(levelKey, sourceId);
    }

    public static void dropLevel(String levelKey) {
        LEDGER.dropLevel(levelKey);
        AGGREGATOR.dropLevel(levelKey);
        TABLE.dropLevel(levelKey);
    }

    /** 光照线程在 getEmission 里调用。 */
    public static int levelAt(String levelKey, long packed) {
        return TABLE.levelAt(levelKey, packed);
    }

    /** 光照线程热路径的快速短路：该维度没有虚拟光时连表都不用查。 */
    public static boolean levelIsEmpty(String levelKey) {
        return TABLE.isEmpty(levelKey);
    }

    public static boolean tick() {
        return QUEUE.tick();
    }

    /** 区块加载：请求按表重放该 Level 的该区块（下一窗口统一走正门）。 */
    public static void markChunkReplay(String levelKey, int chunkX, int chunkZ) {
        // 该维度没有任何虚拟光时，区块加载零成本，不产生请求也不惊动批处理窗口
        if (TABLE.isEmpty(levelKey)) {
            return;
        }
        QUEUE.requestChunk(levelKey, chunkX, chunkZ);
    }

    /**
     * 窗口到达时统一提交：增量聚合 → 写发射表 → 输出脏格（按格去重）。
     * 桥接层把每条脏格走 level.getLightEngine().checkBlock 正门，别无旁路。
     *
     * 性能口径：只遍历「本窗口有源变化的 Level」+「有区块重放请求的 Level」；
     * 聚合器只吃 Delta、只重算受影响连通分量；两者都没动的维度完全不进入循环。
     */
    public static Map<String, List<CellChange>> flush() {
        Set<ChunkRequest> chunks = QUEUE.drainChunks();
        Map<String, List<ChunkRequest>> byKey = new HashMap<>();
        for (ChunkRequest r : chunks) {
            byKey.computeIfAbsent(r.levelKey(), k -> new ArrayList<>()).add(r);
        }

        Set<String> keys = new HashSet<>(LEDGER.drainDirtyLevels());
        keys.addAll(byKey.keySet());

        Map<String, List<CellChange>> result = new HashMap<>();
        for (String key : keys) {
            Delta delta = LEDGER.drainDelta(key);
            Map<Long, CellChange> dirty = new LinkedHashMap<>();
            if (!delta.isEmpty() || AGGREGATOR.isUnknown(key)) {
                for (CellChange c : AGGREGATOR.reconcile(key, delta)) {
                    dirty.put(c.packed(), c);
                }
            }
            for (ChunkRequest req : byKey.getOrDefault(key, List.of())) {
                for (CellChange c : TABLE.replayChunk(key, req.x(), req.z())) {
                    // 聚合差异优先：不能用旧表值把刚算出的撤光覆盖回去
                    dirty.putIfAbsent(c.packed(), c);
                }
            }
            if (dirty.isEmpty()) {
                continue;
            }
            List<CellChange> changes = new ArrayList<>(dirty.values());
            TABLE.applyAll(key, changes);
            result.put(key, changes);
        }
        return result;
    }

    /**
     * 关链路时一次性收干净：把表里所有格变成 level=0 的撤销变更、清掉 ledger /
     * 聚合器 / 待处理 delta，返回给桥接层走唯一正门 checkBlock 撤销。
     * 不清的话 mixin 短路后客户端已收到的光包永远等不到撤销，B 值会残留。
     */
    public static Map<String, List<CellChange>> shutdown() {
        Map<String, List<CellChange>> out = new HashMap<>();
        for (String key : TABLE.keys()) {
            List<CellChange> revocations = TABLE.revokeAll(key);
            if (!revocations.isEmpty()) {
                TABLE.applyAll(key, revocations);
                out.put(key, revocations);
            }
        }
        for (String key : LEDGER.levelKeys()) {
            LEDGER.dropLevel(key);
        }
        for (String key : AGGREGATOR.levelKeys()) {
            AGGREGATOR.dropLevel(key);
        }
        LEDGER.clearDirty();
        QUEUE.drainChunks();
        return out;
    }

    public static String stats() {
        return "cells=" + TABLE.cellCount() + ", levels=" + TABLE.keys().size();
    }
}
