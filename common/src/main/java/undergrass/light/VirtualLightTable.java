package undergrass.light;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 最终发射表：按 Level 分表、按格子索引，packedPos → 等级 0~15。
 * 供光照线程在 BlockLightEngine.getEmission 里只读查询；主线程在 flush 时写入。
 * 纯 Java、并发安全；不碰 MC 内部类、不改 nibble。
 *
 * 另维护「按区块」的二级索引：区块加载重放只扫该区块内的格，不扫全表，
 * 避免区块加载风暴时 replayChunk 退化成 O(区块数 × 全表格数)。
 */
public final class VirtualLightTable {
    private record EmissionCell(int x, int y, int z, int level) {
    }

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, EmissionCell>> emission = new ConcurrentHashMap<>();
    /** levelKey → 区块打包键 → 该区块内的 packed 集合；只由主线程 applyAll 维护。 */
    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, Set<Long>>> byChunk = new ConcurrentHashMap<>();

    private static long chunkKey(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) | (chunkZ & 0xffffffffL);
    }

    private static long chunkKeyOf(EmissionCell c) {
        return chunkKey(c.x() >> 4, c.z() >> 4);
    }

    /** 光照线程调用：拿不到或已撤光都返回 0。 */
    public int levelAt(String levelKey, long packed) {
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        if (t == null) {
            return 0;
        }
        EmissionCell cell = t.get(packed);
        return cell == null ? 0 : cell.level();
    }

    /** 该维度当前没有任何虚拟光：区块加载可直接跳过重放登记。 */
    public boolean isEmpty(String levelKey) {
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        return t == null || t.isEmpty();
    }

    /** 主线程的批处理窗口统一提交，level=0 表示撤光。 */
    public void applyAll(String levelKey, List<CellChange> changes) {
        if (changes.isEmpty()) {
            return;
        }
        ConcurrentHashMap<Long, EmissionCell> t = emission.computeIfAbsent(levelKey,
                k -> new ConcurrentHashMap<>());
        ConcurrentHashMap<Long, Set<Long>> idx = byChunk.computeIfAbsent(levelKey,
                k -> new ConcurrentHashMap<>());
        for (CellChange c : changes) {
            if (c.level() <= 0) {
                EmissionCell old = t.remove(c.packed());
                if (old != null) {
                    unindex(idx, chunkKeyOf(old), c.packed());
                }
            } else {
                EmissionCell cell = new EmissionCell(c.x(), c.y(), c.z(), c.level());
                EmissionCell old = t.put(c.packed(), cell);
                long ck = chunkKeyOf(cell);
                if (old == null || chunkKeyOf(old) != ck) {
                    if (old != null) {
                        unindex(idx, chunkKeyOf(old), c.packed());
                    }
                    idx.computeIfAbsent(ck, k -> ConcurrentHashMap.newKeySet()).add(c.packed());
                }
            }
        }
        if (t.isEmpty()) {
            emission.remove(levelKey, t);
            byChunk.remove(levelKey);
        }
    }

    private static void unindex(ConcurrentHashMap<Long, Set<Long>> idx, long ck, long packed) {
        Set<Long> set = idx.get(ck);
        if (set != null) {
            set.remove(packed);
            if (set.isEmpty()) {
                idx.remove(ck, set);
            }
        }
    }

    /** 区块加载时「按表重新 checkBlock 一遍」：只重放该区块内当前有光的格。 */
    public List<CellChange> replayChunk(String levelKey, int chunkX, int chunkZ) {
        ConcurrentHashMap<Long, Set<Long>> idx = byChunk.get(levelKey);
        if (idx == null) {
            return List.of();
        }
        Set<Long> packedSet = idx.get(chunkKey(chunkX, chunkZ));
        if (packedSet == null || packedSet.isEmpty()) {
            return List.of();
        }
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        if (t == null) {
            return List.of();
        }
        List<CellChange> out = new ArrayList<>(packedSet.size());
        for (long p : packedSet) {
            EmissionCell c = t.get(p);
            if (c != null && c.level() > 0) {
                out.add(new CellChange(p, c.x(), c.y(), c.z(), c.level()));
            }
        }
        return out;
    }

    /** 联机关链路：列出该维度当前所有有光格，供调用方以 level=0 走正门撤销。 */
    public List<CellChange> revokeAll(String levelKey) {
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        if (t == null || t.isEmpty()) {
            return List.of();
        }
        List<CellChange> out = new ArrayList<>(t.size());
        for (Map.Entry<Long, EmissionCell> entry : t.entrySet()) {
            EmissionCell c = entry.getValue();
            if (c.level() > 0) {
                out.add(new CellChange(entry.getKey(), c.x(), c.y(), c.z(), 0));
            }
        }
        return out;
    }

    public Set<String> keys() {
        return emission.keySet();
    }

    public void dropLevel(String levelKey) {
        emission.remove(levelKey);
        byChunk.remove(levelKey);
    }

    public int cellCount() {
        int n = 0;
        for (ConcurrentHashMap<Long, EmissionCell> t : emission.values()) {
            n += t.size();
        }
        return n;
    }
}
