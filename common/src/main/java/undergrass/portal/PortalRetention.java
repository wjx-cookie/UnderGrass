package undergrass.portal;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 强加载票 / 视图漏斗的滞留窗口（纯逻辑）。
 *
 * 命中（wanted 里已有）只刷新过期时间，不产生任何增删；只有「一段时间没再被
 * 需要」的区块才退出集合。于是转头、小幅走动、站在门口来回瞄，票和视图集都
 * 不动 —— 命中缓存几乎零开销，也不会在阈值上反复 add/removeRegionTicket。
 */
public final class PortalRetention {
    private final Map<String, Map<Long, Long>> expiry = new HashMap<>();

    /** 返回这一周期实际生效的集合：wanted ∪ 仍在滞留期内的旧项。 */
    public Set<Long> retain(String dim, Set<Long> wanted, long nowMillis, long holdMillis) {
        Map<Long, Long> e = expiry.computeIfAbsent(dim, k -> new HashMap<>());
        long until = nowMillis + Math.max(0L, holdMillis);
        for (Long key : wanted) {
            e.put(key, until);
        }
        e.entrySet().removeIf(en -> en.getValue() < nowMillis);
        Set<Long> out = new HashSet<>(wanted);
        out.addAll(e.keySet());
        return out;
    }

    public Set<String> keySet() {
        return new HashSet<>(expiry.keySet());
    }

    public void drop(String dim) {
        expiry.remove(dim);
    }

    public void clear() {
        expiry.clear();
    }
}
