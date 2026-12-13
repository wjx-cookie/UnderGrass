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
 * 连通聚类用空间哈希桶（桶大小 R+1，切比雪夫距离 <= R 的两点桶坐标差 <= 1，
 * 只查 3×3×3=27 个邻桶），把邻居搜索从 O(n²) 降到 O(n·桶密度)。
 */
public final class LightAggregator {
    private static final int BUCKET_BITS = 21;
    private static final long BUCKET_MASK = (1L << BUCKET_BITS) - 1;

    private final int mergeRadius;
    private final int splitRadius;
    private final int minSources;

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public LightAggregator(int mergeRadius, int splitRadius, int minSources) {
        this.mergeRadius = mergeRadius;
        this.splitRadius = splitRadius;
        this.minSources = minSources;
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

    public List<CellChange> reconcile(String levelKey, List<LightCell> cells) {
        State st = states.computeIfAbsent(levelKey, k -> new State());
        Map<Long, LightCell> byPacked = new HashMap<>();
        for (LightCell c : cells) {
            byPacked.put(c.packed(), c);
        }

        Map<Long, Integer> output = new HashMap<>();
        Map<Long, LightCell> coords = new HashMap<>();
        Set<Long> consumed = new HashSet<>();
        Map<Long, Cluster> nextClusters = new HashMap<>();

        // 1) 迟滞：上次已合并的 cluster，只要没散到 splitRadius 外、只数还够，就沿用旧代表格
        for (Cluster cluster : st.clusters.values()) {
            List<LightCell> present = new ArrayList<>();
            for (long p : cluster.members) {
                LightCell cell = byPacked.get(p);
                if (cell != null) {
                    present.add(cell);
                }
            }
            if (present.isEmpty()) {
                continue;
            }
            int total = 0;
            for (LightCell c : present) {
                total += c.sources();
            }
            LightCell anchor = byPacked.get(cluster.representative);
            if (anchor == null) {
                anchor = present.get(0); // 代表格没源了：换一个，算一次代表格变化
            }
            int maxDist = 0;
            for (LightCell c : present) {
                maxDist = Math.max(maxDist, distance(anchor, c));
            }
            if (total >= minSources && present.size() >= 2 && maxDist <= splitRadius) {
                long rep = anchor.packed();
                output.put(rep, maxLevel(present));
                coords.put(rep, anchor);
                Cluster next = new Cluster(rep);
                for (LightCell c : present) {
                    next.members.add(c.packed());
                    consumed.add(c.packed());
                }
                nextClusters.put(rep, next);
            }
        }

        // 2) 剩余格按 mergeRadius 做连通聚类（空间哈希桶，只查 27 邻桶）
        int bs = Math.max(1, mergeRadius + 1);
        Map<Long, List<LightCell>> buckets = new HashMap<>();
        for (LightCell c : cells) {
            if (consumed.contains(c.packed())) {
                continue;
            }
            long bk = bucketKey(Math.floorDiv(c.x(), bs), Math.floorDiv(c.y(), bs),
                    Math.floorDiv(c.z(), bs));
            buckets.computeIfAbsent(bk, k -> new ArrayList<>()).add(c);
        }
        Set<Long> visited = new HashSet<>();
        for (LightCell cell : cells) {
            if (consumed.contains(cell.packed()) || visited.contains(cell.packed())) {
                continue;
            }
            List<LightCell> group = new ArrayList<>();
            Deque<LightCell> queue = new ArrayDeque<>();
            queue.add(cell);
            visited.add(cell.packed());
            while (!queue.isEmpty()) {
                LightCell cur = queue.poll();
                group.add(cur);
                int bx = Math.floorDiv(cur.x(), bs);
                int by = Math.floorDiv(cur.y(), bs);
                int bz = Math.floorDiv(cur.z(), bs);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            List<LightCell> cand = buckets.get(bucketKey(bx + dx, by + dy, bz + dz));
                            if (cand == null) {
                                continue;
                            }
                            for (LightCell other : cand) {
                                if (consumed.contains(other.packed()) || visited.contains(other.packed())) {
                                    continue;
                                }
                                if (distance(cur, other) <= mergeRadius) {
                                    visited.add(other.packed());
                                    queue.add(other);
                                }
                            }
                        }
                    }
                }
            }
            int total = 0;
            for (LightCell c : group) {
                total += c.sources();
            }
            if (group.size() >= 2 && total >= minSources) {
                LightCell rep = nearestToCentroid(group);
                output.put(rep.packed(), maxLevel(group));
                coords.put(rep.packed(), rep);
                Cluster next = new Cluster(rep.packed());
                for (LightCell c : group) {
                    next.members.add(c.packed());
                }
                nextClusters.put(rep.packed(), next);
            } else {
                for (LightCell c : group) {
                    output.put(c.packed(), c.level());
                    coords.put(c.packed(), c);
                }
            }
        }
        st.clusters = nextClusters;

        // 3) 与上次输出比对：代表格和等级都没变 → 零变更
        Map<Long, LightCell> prevCoords = st.lastCoords;
        List<CellChange> changes = new ArrayList<>();
        Set<Long> all = new HashSet<>(st.lastOutput.keySet());
        all.addAll(output.keySet());
        for (long p : all) {
            int before = st.lastOutput.getOrDefault(p, 0);
            int after = output.getOrDefault(p, 0);
            if (before == after) {
                continue;
            }
            LightCell coord = coords.get(p);
            if (coord == null) {
                coord = prevCoords.get(p); // 撤光时仍要带上坐标给 checkBlock
            }
            if (coord != null) {
                changes.add(new CellChange(p, coord.x(), coord.y(), coord.z(), after));
            }
        }
        st.lastOutput = output;
        // 整体替换而非累积：否则玩家走过多少格就留多少坐标，长期运行内存单调增长
        st.lastCoords = coords;
        return changes;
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
            if (d < bestDist) {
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
        Map<Long, Cluster> clusters = new HashMap<>();
        Map<Long, Integer> lastOutput = new HashMap<>();
        Map<Long, LightCell> lastCoords = new HashMap<>();
    }
}
