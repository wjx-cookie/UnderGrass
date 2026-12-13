package undergrass.light;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 源登记：只记录「哪个源占了哪一格」，供撤销与引用计数用。
 * 真正决定「哪些格子有光」的是聚合器输出，故这里按实体存不会产生光照条目。
 * 纯 Java、并发安全：主线程写，聚合器同线程读。
 *
 * 版本号按 Level 分开：主世界一个玩家移动，不该让下界/末地/自定义维度
 * 也跟着跑一遍全量聚合。
 */
public final class SourceLedger {
    private record Entry(long packed, int x, int y, int z, int level) {
    }

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, Entry>> byLevel = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> versions = new ConcurrentHashMap<>();

    private static ConcurrentHashMap<Long, Entry> table(ConcurrentHashMap<String, ConcurrentHashMap<Long, Entry>> map,
                                                        String levelKey) {
        return map.computeIfAbsent(levelKey, k -> new ConcurrentHashMap<>());
    }

    private void bump(String levelKey) {
        versions.computeIfAbsent(levelKey, k -> new AtomicLong()).incrementAndGet();
    }

    /** 登记或移动一个源；静止时桥接层不会调用。 */
    public void put(String levelKey, long sourceId, long packed, int x, int y, int z, int level) {
        table(byLevel, levelKey).put(sourceId, new Entry(packed, x, y, z, level));
        bump(levelKey);
    }

    public void remove(String levelKey, long sourceId) {
        ConcurrentHashMap<Long, Entry> t = byLevel.get(levelKey);
        if (t != null) {
            t.remove(sourceId);
            bump(levelKey);
            // 清掉空表，避免长期没有源的维度仍被每窗口空跑一遍
            if (t.isEmpty()) {
                byLevel.remove(levelKey, t);
            }
        }
    }

    public void dropLevel(String levelKey) {
        byLevel.remove(levelKey);
        versions.remove(levelKey);
    }

    /** 单调递增，供批处理窗口判断「这个 Level 的源集合根本没动」。 */
    public long versionOf(String levelKey) {
        AtomicLong v = versions.get(levelKey);
        return v == null ? 0L : v.get();
    }

    public Set<String> levelKeys() {
        return byLevel.keySet();
    }

    /** 按格汇总：同格多源只一条，等级取 max，sources 记只数。 */
    public List<LightCell> snapshot(String levelKey) {
        ConcurrentHashMap<Long, Entry> t = byLevel.get(levelKey);
        if (t == null || t.isEmpty()) {
            return List.of();
        }
        Map<Long, Agg> agg = new HashMap<>();
        for (Entry e : t.values()) {
            // 条件不发光（如水下熄灭）应走 remove，而不是 register(level=0)；
            // 这里再兜一层，避免误传 0 的源占格、拉高 sources 计数、干扰聚合阈值
            if (e.level() <= 0) {
                continue;
            }
            Agg a = agg.computeIfAbsent(e.packed(), k -> new Agg(e.x(), e.y(), e.z()));
            a.level = Math.max(a.level, e.level());
            a.sources++;
        }
        List<LightCell> out = new ArrayList<>(agg.size());
        for (Map.Entry<Long, Agg> e : agg.entrySet()) {
            Agg a = e.getValue();
            out.add(new LightCell(e.getKey(), a.x, a.y, a.z, a.level, a.sources));
        }
        return out;
    }

    private static final class Agg {
        final int x;
        final int y;
        final int z;
        int level;
        int sources;

        Agg(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
