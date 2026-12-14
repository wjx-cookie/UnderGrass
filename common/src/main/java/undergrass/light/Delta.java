package undergrass.light;

import java.util.Map;
import java.util.Set;

/**
 * 一个批处理窗口内「按格汇总后」真正变化的输入。
 * upserts：新增或 level/sources 变了的格；removals：整格没源的格。
 * 由 SourceLedger 增量维护，聚合器据此只重算受影响的连通分量，
 * 复杂度与变化量成正比，而不是与全表格数成正比。
 */
public record Delta(Map<Long, LightCell> upserts, Set<Long> removals) {
    public static final Delta EMPTY = new Delta(Map.of(), Set.of());

    public boolean isEmpty() {
        return upserts.isEmpty() && removals.isEmpty();
    }
}
