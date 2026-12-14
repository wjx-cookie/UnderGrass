package undergrass.light;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 邻近聚合，带迟滞：半径 R 内达到 N 只才合，散到 R+2 才拆；
 * 只有输出格集合或等级变化才算一次变更，避免在阈值上反复合拆。
 * 纯 Java，只在 flush 的主线程上跑。
 *
 * 增量口径：输入格、空间哈希桶、迟滞 cluster、输出表都在两次窗口间持久维护，
 * 每窗口只处理 Delta 涉及的格，并只重算「受影响连通分量」——切比雪夫距离
 * <= R 的连通性保证一个格的变化不可能影响邻域之外的分量。迟滞判定每窗口
 * 重跑一遍（与全量版同语义），但只遍历 cluster 成员，不扫全表。
 * 复杂度从每窗口 O(全表格数 × 27 × 桶密度) 降为
 * O(cluster 成员数 + 受影响分量 × 27 × 桶密度 + 受影响输出键数)，静止窗口 O(0)。
 * 代表格改成按 packed 打破并列，与遍历/哈希顺序无关，不会无端抖动产生光包。
 */
public final class LightAggregator {
    private static final int BUCKET_BITS = 21;
    private static final long BUCKET_MASK = (1L << BUCKET_BITS) - 1;

    private final int mergeRadius;
    private final int splitRadius;
    private final int minSources;
    private final int bucketSize;

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public LightAggregator(int mergeRadius, int splitRadius, int minSources) {
        this.mergeRadius = mergeRadius;
        this.splitRadius = splitRadius;
        this.minSources = minSources;
        this.bucketSize = Math.max(1, mergeRadius + 1);
    }

    public Set<String> levelKeys() {
        return states.keySet();
    }

    public boolean isUnknown(String levelKey) {
        return !states.containsKey(levelKey);
    }

    /** 维度卸载时清掉该 Level 的迟滞状态，避免重新进入时拿陈旧 lastOutput 比对。 */
    public void dropLevel(String levelKey) {
        states.remove(levelKey);
    }

    /** 桶坐标低位打包；即便不同大坐标撞到同一低位，最终仍由 distance 精确判定，不会错合。 */
    private static long bucketKey(int bx, int by, int bz) {
        return ((bx & BUCKET_MASK) << (2 * BUCKET_BITS))
                | ((by & BUCKET_MASK) << BUCKET_BITS)
                | (bz & BUCKET_MASK);
    }

    private long bucketKeyOf(LightCell c) {
        return bucketKey(Math.floorDiv(c.x(), bucketSize), Math.floorDiv(c.y(), bucketSize),
                Math.floorDiv(c.z(), bucketSize));
    }

    /** 兼容入口：全量列表转成 Delta。热路径用 reconcile(levelKey, Delta)。 */
    public List<CellChange> reconcile(String levelKey, List<LightCell> cells) {
        State st = states.get(levelKey);
        Map<Long, LightCell> current = st == null ? Map.of() : st.cells;
        Map<Long, LightCell> upserts = new HashMap<>();
        Set<Long> removals = new HashSet<>();
        for (LightCell c : cells) {
            upserts.put(c.packed(), c);
        }
        for (long p : current.keySet()) {
            if (!upserts.containsKey(p)) {
                removals.add(p);
            }
        }
        return reconcile(levelKey, new Delta(upserts, removals));
    }

    /** 脏驱动：只重算 Delta 涉及的迟滞 cluster 与连通分量。 */
    public List<CellChange> reconcile(String levelKey, Delta delta) {
        State st = states.computeIfAbsent(levelKey, k -> new State());
        if (delta.isEmpty()) {
            return List.of();
        }

        Set<Long> seeds = new HashSet<>();
        Set<Long> affectedKeys = new HashSet<>();

        // 1) 删除：格没了会让原连通分量分拆，把邻域仍存在的格作为重算种子
        for (long packed : delta.removals()) {
            LightCell old = st.cells.remove(packed);
            if (old == null) {
                continue;
            }
            removeFromBucket(st, old);
            Long out = st.cellOutput.remove(packed);
            if (out != null) {
                affectedKeys.add(out);
            }
            st.cellCluster.remove(packed);
            for (LightCell n : neighborCells(st, old)) {
                if (distance(old, n) <= splitRadius) {
                    seeds.add(n.packed());
                }
            }
        }

        // 2) 新增/等级变：格本身是种子，27 邻桶会把受影响分量整块带进来
        for (LightCell c : delta.upserts().values()) {
            if (st.cells.put(c.packed(), c) == null) {
                addToBucket(st, c);
            }
            Long out = st.cellOutput.get(c.packed());
            if (out != null) {
                affectedKeys.add(out);
            }
            seeds.add(c.packed());
        }

        Map<Long, Integer> newOutputs = new HashMap<>();
        Map<Long, LightCell> newCoords = new HashMap<>();

        // 3) 迟滞：每个有 delta 的窗口都重判一遍全部 cluster（全量版同语义：
        // 新建的合并 cluster 若已散过 splitRadius，下一窗口就会被拆开重聚）
        // 这里只遍历 cluster 成员，不扫全表；最贵的 27 邻桶仍只跑受影响分量。
        for (long rep : new HashSet<>(st.clusters.keySet())) {
            Cluster cluster = st.clusters.remove(rep);
            if (cluster == null) {
                continue;
            }
            affectedKeys.add(rep);
            List<LightCell> present = new ArrayList<>();
            for (long p : cluster.members) {
                st.cellCluster.remove(p);
                st.cellOutput.remove(p);
                seeds.add(p);
                LightCell c = st.cells.get(p);
                if (c != null) {
                    present.add(c);
                }
            }
            if (present.isEmpty()) {
                continue;
            }
            int total = 0;
            for (LightCell c : present) {
                total += c.sources();
            }
            LightCell anchor = st.cells.get(cluster.representative);
            if (anchor == null) {
                anchor = fallbackAnchor(present); // 代表格没源了：确定性换一个
            }
            int maxDist = 0;
            for (LightCell c : present) {
                maxDist = Math.max(maxDist, distance(anchor, c));
            }
            if (total >= minSources && present.size() >= 2 && maxDist <= splitRadius) {
                Cluster next = new Cluster(anchor.packed());
                for (LightCell c : present) {
                    next.members.add(c.packed());
                    st.cellCluster.put(c.packed(), next.representative);
                    st.cellOutput.put(c.packed(), next.representative);
                }
                st.clusters.put(next.representative, next);
                newOutputs.put(next.representative, maxLevel(present));
                newCoords.put(next.representative, anchor);
            }
        }

        // 迟滞保留下来的格不参与本轮自由聚类，与全量版 consumed 同义
        Set<Long> consumed = new HashSet<>();
        for (Cluster cluster : st.clusters.values()) {
            consumed.addAll(cluster.members);
        }

        // 4) 从种子出发只走受影响连通分量（空间哈希桶，只查 27 邻桶）
        Set<Long> visited = new HashSet<>();
        List<List<LightCell>> groups = new ArrayList<>();
        for (long seed : seeds) {
            if (consumed.contains(seed) || visited.contains(seed)) {
                continue;
            }
            LightCell start = st.cells.get(seed);
            if (start == null) {
                continue;
            }
            List<LightCell> group = new ArrayList<>();
            Deque<LightCell> queue = new ArrayDeque<>();
            queue.add(start);
            visited.add(seed);
            while (!queue.isEmpty()) {
                LightCell cur = queue.poll();
                group.add(cur);
                for (LightCell other : neighborCells(st, cur)) {
                    long p = other.packed();
                    if (consumed.contains(p) || visited.contains(p)
                            || distance(cur, other) > mergeRadius) {
                        continue;
                    }
                    visited.add(p);
                    queue.add(other);
                }
            }
            groups.add(group);
        }

        // 5) 对每个受影响分量重新决定合并还是独立输出
        for (List<LightCell> group : groups) {
            for (LightCell c : group) {
                Long out = st.cellOutput.remove(c.packed());
                if (out != null) {
                    affectedKeys.add(out);
                }
            }
            int total = 0;
            for (LightCell c : group) {
                total += c.sources();
            }
            if (group.size() >= 2 && total >= minSources) {
                LightCell rep = nearestToCentroid(group);
                newOutputs.put(rep.packed(), maxLevel(group));
                newCoords.put(rep.packed(), rep);
                Cluster next = new Cluster(rep.packed());
                for (LightCell c : group) {
                    next.members.add(c.packed());
                    st.cellCluster.put(c.packed(), rep.packed());
                    st.cellOutput.put(c.packed(), rep.packed());
                }
                st.clusters.put(rep.packed(), next);
            } else {
                for (LightCell c : group) {
                    newOutputs.put(c.packed(), c.level());
                    newCoords.put(c.packed(), c);
                    st.cellOutput.put(c.packed(), c.packed());
                }
            }
        }

        // 6) 只比对受影响的输出键：代表格和等级都没变 → 零变更
        Set<Long> all = new HashSet<>(affectedKeys);
        all.addAll(newOutputs.keySet());
        List<CellChange> changes = new ArrayList<>();
        for (long p : all) {
            int before = st.lastOutput.getOrDefault(p, 0);
            int after = newOutputs.getOrDefault(p, 0);
            if (before == after) {
                continue;
            }
            LightCell coord = after > 0 ? newCoords.get(p) : st.lastCoords.remove(p);
            if (after > 0) {
                st.lastOutput.put(p, after);
                st.lastCoords.put(p, coord);
            } else {
                st.lastOutput.remove(p);
            }
            if (coord != null) {
                changes.add(new CellChange(p, coord.x(), coord.y(), coord.z(), after));
            }
        }
        return changes;
    }

    private void addToBucket(State st, LightCell c) {
        st.buckets.computeIfAbsent(bucketKeyOf(c), k -> new HashSet<>()).add(c.packed());
    }

    private void removeFromBucket(State st, LightCell c) {
        long key = bucketKeyOf(c);
        Set<Long> bucket = st.buckets.get(key);
        if (bucket != null) {
            bucket.remove(c.packed());
            if (bucket.isEmpty()) {
                st.buckets.remove(key);
            }
        }
    }

    /** 27 邻桶内当前仍存在的格；连通性判定仍由调用方用 distance 精确完成。 */
    private List<LightCell> neighborCells(State st, LightCell c) {
        List<LightCell> out = new ArrayList<>();
        int bx = Math.floorDiv(c.x(), bucketSize);
        int by = Math.floorDiv(c.y(), bucketSize);
        int bz = Math.floorDiv(c.z(), bucketSize);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Set<Long> bucket = st.buckets.get(bucketKey(bx + dx, by + dy, bz + dz));
                    if (bucket == null) {
                        continue;
                    }
                    for (long p : bucket) {
                        LightCell other = st.cells.get(p);
                        if (other != null && p != c.packed()) {
                            out.add(other);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static int distance(LightCell a, LightCell b) {
        return Math.max(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y())),
                Math.abs(a.z() - b.z()));
    }

    private static int maxLevel(List<LightCell> group) {
        int max = 0;
        for (LightCell c : group) {
            max = Math.max(max, c.level());
        }
        return max;
    }

    /** 代表格没源时按 packed 兜底，避免 HashSet 遍历顺序影响输出。 */
    private static LightCell fallbackAnchor(List<LightCell> present) {
        LightCell best = present.get(0);
        for (LightCell c : present) {
            if (c.packed() < best.packed()) best = c;
        }
        return best;
    }

    /** 并列最近时取 packed 最小，代表格不随遍历顺序抖动。 */
    private static LightCell nearestToCentroid(List<LightCell> group) {
        long sx = 0;
        long sy = 0;
        long sz = 0;
        for (LightCell c : group) {
            sx += c.x();
            sy += c.y();
            sz += c.z();
        }
        int cx = (int) (sx / group.size());
        int cy = (int) (sy / group.size());
        int cz = (int) (sz / group.size());
        LightCell best = group.get(0);
        long bestDist = Long.MAX_VALUE;
        for (LightCell c : group) {
            long dx = c.x() - cx;
            long dy = c.y() - cy;
            long dz = c.z() - cz;
            long d = dx * dx + dy * dy + dz * dz;
            if (d < bestDist || (d == bestDist && c.packed() < best.packed())) {
                bestDist = d;
                best = c;
            }
        }
        return best;
    }

    private static final class Cluster {
        final long representative;
        final Set<Long> members = new HashSet<>();

        Cluster(long representative) {
            this.representative = representative;
        }
    }

    private static final class State {
        /** 持久化的输入格 / 桶索引，避免每窗口全量重建。 */
        final Map<Long, LightCell> cells = new HashMap<>();
        final Map<Long, Set<Long>> buckets = new HashMap<>();
        /** 迟滞 cluster；key 与 Cluster.representative 一致。 */
        final Map<Long, Cluster> clusters = new HashMap<>();
        /** 格 → 所属迟滞 cluster 的代表格。 */
        final Map<Long, Long> cellCluster = new HashMap<>();
        /** 格 → 当前贡献到的输出键（独立时是自身，合并时是代表格）。 */
        final Map<Long, Long> cellOutput = new HashMap<>();
        final Map<Long, Integer> lastOutput = new HashMap<>();
        final Map<Long, LightCell> lastCoords = new HashMap<>();
    }
}
