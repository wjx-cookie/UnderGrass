package undergrass.light;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 源登记：按「源 → 格」和「格 → 源集合」双向维护，并把本窗口变化的格记成 Delta。
 * 真正的发射输出由聚合器决定，这里不产生光照条目。
 *
 * 复杂度：put/remove 只碰源所在的那一格（同格多源取 max，删除 max 才重扫格内源），
 * 每窗口 drainDelta 只输出变化的格，不再对全部源做 O(S) 全量快照。
 * 纯 Java，主线程写、聚合器同线程读；外层用并发容器兜底。
 */
public final class SourceLedger {
    /** 一格内有哪些源、各是什么等级；max 是缓存的聚合等级。 */
    private static final class CellState {
        final int x;
        final int y;
        final int z;
        final Map<Long, Integer> levels = new HashMap<>();
        int max;

        CellState(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void recomputeMax() {
            int m = 0;
            for (int level : levels.values()) {
                m = Math.max(m, level);
            }
            max = m;
        }
    }

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, CellState>> cells = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, Long>> sourceCell = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<Long>> dirtyCells = new ConcurrentHashMap<>();
    /** 本窗口有源变化的 Level；flush 只遍历它，不再并集全部维度。 */
    private final Set<String> dirtyLevels = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, AtomicLong> versions = new ConcurrentHashMap<>();

    private static <V> ConcurrentHashMap<Long, V> table(
            ConcurrentHashMap<String, ConcurrentHashMap<Long, V>> map, String levelKey) {
        return map.computeIfAbsent(levelKey, k -> new ConcurrentHashMap<>());
    }

    private void bump(String levelKey) {
        versions.computeIfAbsent(levelKey, k -> new AtomicLong()).incrementAndGet();
    }

    private void markDirty(String levelKey, long packed) {
        dirtyCells.computeIfAbsent(levelKey, k -> ConcurrentHashMap.newKeySet()).add(packed);
        dirtyLevels.add(levelKey);
    }

    /** 登记或移动一个源；静止（同格同等级）时桥接层不会调用，这里再兜一层。 */
    public void put(String levelKey, long sourceId, long packed, int x, int y, int z, int level) {
        level = Math.max(0, Math.min(15, level));
        ConcurrentHashMap<Long, Long> sc = table(sourceCell, levelKey);
        ConcurrentHashMap<Long, CellState> cs = table(cells, levelKey);
        Long oldPacked = sc.get(sourceId);
        if (oldPacked != null && oldPacked == packed) {
            CellState cell = cs.get(packed);
            Integer old = cell == null ? null : cell.levels.get(sourceId);
            if (old != null && old == level) {
                return; // 完全没变：不 bump、不进脏集合
            }
            cell.levels.put(sourceId, level);
            if (level > cell.max) {
                cell.max = level;
            } else if (old == cell.max) {
                cell.recomputeMax();
            }
            markDirty(levelKey, packed);
            bump(levelKey);
            return;
        }
        if (oldPacked != null) {
            detach(levelKey, sourceId, oldPacked);
        }
        CellState cell = cs.computeIfAbsent(packed, k -> new CellState(x, y, z));
        cell.levels.put(sourceId, level);
        if (level > cell.max) {
            cell.max = level;
        }
        sc.put(sourceId, packed);
        markDirty(levelKey, packed);
        bump(levelKey);
    }

    private void detach(String levelKey, long sourceId, long packed) {
        ConcurrentHashMap<Long, CellState> cs = cells.get(levelKey);
        CellState cell = cs == null ? null : cs.get(packed);
        if (cell != null) {
            Integer old = cell.levels.remove(sourceId);
            if (old != null) {
                if (cell.levels.isEmpty()) {
                    cs.remove(packed);
                } else if (old == cell.max) {
                    cell.recomputeMax();
                }
                markDirty(levelKey, packed);
            }
        }
        ConcurrentHashMap<Long, Long> sc = sourceCell.get(levelKey);
        if (sc != null) {
            sc.remove(sourceId);
        }
    }

    public void remove(String levelKey, long sourceId) {
        ConcurrentHashMap<Long, Long> sc = sourceCell.get(levelKey);
        if (sc == null) {
            return;
        }
        Long packed = sc.remove(sourceId);
        if (packed == null) {
            return;
        }
        ConcurrentHashMap<Long, CellState> cs = cells.get(levelKey);
        CellState cell = cs == null ? null : cs.get(packed);
        if (cell != null) {
            Integer old = cell.levels.remove(sourceId);
            if (cell.levels.isEmpty()) {
                cs.remove(packed);
            } else if (old != null && old == cell.max) {
                cell.recomputeMax();
            }
        }
        markDirty(levelKey, packed);
        bump(levelKey);
        pruneEmpty(levelKey);
    }

    /** 清掉空表，避免长期没有源的维度仍被每窗口空跑一遍。 */
    private void pruneEmpty(String levelKey) {
        ConcurrentHashMap<Long, CellState> cs = cells.get(levelKey);
        if (cs != null && cs.isEmpty()) {
            cells.remove(levelKey, cs);
        }
        ConcurrentHashMap<Long, Long> sc = sourceCell.get(levelKey);
        if (sc != null && sc.isEmpty()) {
            sourceCell.remove(levelKey, sc);
        }
        // 脏集合保留到 flush：本窗口的撤光变更不能被清掉
    }

    public void dropLevel(String levelKey) {
        cells.remove(levelKey);
        sourceCell.remove(levelKey);
        dirtyCells.remove(levelKey);
        dirtyLevels.remove(levelKey);
        versions.remove(levelKey);
    }

    public void clearDirty() {
        dirtyCells.clear();
        dirtyLevels.clear();
    }

    /** 单调递增，供统计/调试；flush 不再靠它判断是否重算。 */
    public long versionOf(String levelKey) {
        AtomicLong v = versions.get(levelKey);
        return v == null ? 0L : v.get();
    }

    public Set<String> levelKeys() {
        return cells.keySet();
    }

    /**
     * 快照后只移除快照内的项：若光照线程在快照与清理之间又加了请求，
     * 它会留到下一窗口，不会被一次 clear 吞掉。
     */
    public Set<String> drainDirtyLevels() {
        if (dirtyLevels.isEmpty()) {
            return Set.of();
        }
        Set<String> out = new HashSet<>(dirtyLevels);
        dirtyLevels.removeAll(out);
        return out;
    }

    /** 只输出本窗口变化的格，O(变化格数)。 */
    public Delta drainDelta(String levelKey) {
        Set<Long> dirty = dirtyCells.remove(levelKey);
        if (dirty == null || dirty.isEmpty()) {
            return Delta.EMPTY;
        }
        ConcurrentHashMap<Long, CellState> cs = cells.get(levelKey);
        Map<Long, LightCell> upserts = new HashMap<>();
        Set<Long> removals = new HashSet<>();
        for (long packed : dirty) {
            CellState cell = cs == null ? null : cs.get(packed);
            if (cell == null || cell.levels.isEmpty() || cell.max <= 0) {
                removals.add(packed);
            } else {
                upserts.put(packed, new LightCell(packed, cell.x, cell.y, cell.z,
                        cell.max, cell.levels.size()));
            }
        }
        return upserts.isEmpty() && removals.isEmpty()
                ? Delta.EMPTY : new Delta(upserts, removals);
    }

    /** 全量按格汇总，仅用于兼容入口与对照测试；热路径不调用。 */
    public List<LightCell> snapshot(String levelKey) {
        ConcurrentHashMap<Long, CellState> cs = cells.get(levelKey);
        if (cs == null || cs.isEmpty()) {
            return List.of();
        }
        List<LightCell> out = new ArrayList<>(cs.size());
        for (Map.Entry<Long, CellState> e : cs.entrySet()) {
            CellState cell = e.getValue();
            if (cell.max > 0) {
                out.add(new LightCell(e.getKey(), cell.x, cell.y, cell.z,
                        cell.max, cell.levels.size()));
            }
        }
        return out;
    }
}
