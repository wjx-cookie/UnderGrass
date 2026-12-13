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
 */
public final class VirtualLightTable {
    private record EmissionCell(int x, int y, int z, int level) {
    }

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, EmissionCell>> emission = new ConcurrentHashMap<>();

    /** 光照线程调用：拿不到或已撤光都返回 0。 */
    public int levelAt(String levelKey, long packed) {
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        if (t == null) {
            return 0;
        }
        EmissionCell cell = t.get(packed);
        return cell == null ? 0 : cell.level();
    }

    /** 主线程的批处理窗口统一提交，level=0 表示撤光。 */
    public void applyAll(String levelKey, List<CellChange> changes) {
        if (changes.isEmpty()) {
            return;
        }
        ConcurrentHashMap<Long, EmissionCell> t = emission.computeIfAbsent(levelKey,
                k -> new ConcurrentHashMap<>());
        for (CellChange c : changes) {
            if (c.level() <= 0) {
                t.remove(c.packed());
            } else {
                t.put(c.packed(), new EmissionCell(c.x(), c.y(), c.z(), c.level()));
            }
        }
    }

    /** 区块加载时「按表重新 checkBlock 一遍」：只重放该区块内当前有光的格。 */
    public List<CellChange> replayChunk(String levelKey, int chunkX, int chunkZ) {
        ConcurrentHashMap<Long, EmissionCell> t = emission.get(levelKey);
        if (t == null || t.isEmpty()) {
            return List.of();
        }
        List<CellChange> out = new ArrayList<>();
        for (Map.Entry<Long, EmissionCell> e : t.entrySet()) {
            EmissionCell c = e.getValue();
            if ((c.x() >> 4) == chunkX && (c.z() >> 4) == chunkZ) {
                out.add(new CellChange(e.getKey(), c.x(), c.y(), c.z(), c.level()));
            }
        }
        return out;
    }

    public Set<String> keys() {
        return emission.keySet();
    }

    public void dropLevel(String levelKey) {
        emission.remove(levelKey);
    }

    public int cellCount() {
        int n = 0;
        for (ConcurrentHashMap<Long, EmissionCell> t : emission.values()) {
            n += t.size();
        }
        return n;
    }
}
