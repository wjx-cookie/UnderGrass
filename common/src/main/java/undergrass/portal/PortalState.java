package undergrass.portal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 绑定关系的纯内存主表：一端 → 一对；所有写入都标脏，由桥接层决定何时
 * 落盘 / 发包。纯逻辑，不碰 MC 内部类，线程安全（服务端主线程与网络线程）。
 */
public final class PortalState {
    private final Map<String, PortalPair> byEnd = new ConcurrentHashMap<>();
    private final Map<String, PortalPair> pairs = new ConcurrentHashMap<>();
    private volatile boolean dirty = true;

    public PortalState() {
    }

    public List<PortalPair> pairs() {
        return new ArrayList<>(pairs.values());
    }

    public PortalPair pairOf(PortalEnd end) {
        return byEnd.get(end.key());
    }

    public PortalEnd other(PortalEnd end) {
        PortalPair pair = byEnd.get(end.key());
        return pair == null ? null : pair.other(end);
    }

    public boolean isBound(PortalEnd end) {
        return byEnd.containsKey(end.key());
    }

    /** 只接受一对一：任一端已绑定就直接拒绝，不产生半绑定状态。 */
    public boolean bind(PortalEnd a, PortalEnd b) {
        String ka = a.key();
        String kb = b.key();
        if (byEnd.containsKey(ka) || byEnd.containsKey(kb)) {
            return false;
        }
        PortalPair pair = new PortalPair(a, b);
        // 双写用 putIfAbsent 收口，避免并发下产生两对互相矛盾的绑定。
        if (byEnd.putIfAbsent(ka, pair) != null || byEnd.putIfAbsent(kb, pair) != null) {
            byEnd.remove(ka, pair);
            byEnd.remove(kb, pair);
            return false;
        }
        pairs.put(pairKey(a, b), pair);
        dirty = true;
        return true;
    }

    /** 解绑一对并返回被移除的那对（供破坏联动使用）。 */
    public PortalPair unbind(PortalEnd end) {
        PortalPair pair = byEnd.remove(end.key());
        if (pair == null) {
            return null;
        }
        byEnd.remove(pair.a().key(), pair);
        byEnd.remove(pair.b().key(), pair);
        pairs.remove(pairKey(pair.a(), pair.b()));
        dirty = true;
        return pair;
    }

    public void putSnapshot(PortalEnd end, PortalFrame frame, long time) {
        PortalPair pair = byEnd.get(end.key());
        if (pair != null) {
            pair.putSnapshot(end, frame, time);
            dirty = true;
        }
    }

    public boolean consumeDirty() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    public void load(Collection<PortalPair> loaded) {
        byEnd.clear();
        pairs.clear();
        for (PortalPair pair : loaded) {
            byEnd.put(pair.a().key(), pair);
            byEnd.put(pair.b().key(), pair);
            pairs.put(pairKey(pair.a(), pair.b()), pair);
        }
        dirty = false;
    }

    private static String pairKey(PortalEnd a, PortalEnd b) {
        String x = a.key();
        String y = b.key();
        return x.compareTo(y) <= 0 ? x + "<>" + y : y + "<>" + x;
    }
}
