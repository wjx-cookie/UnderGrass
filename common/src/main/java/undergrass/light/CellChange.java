package undergrass.light;

/**
 * 聚合器输出的一条变更：某格应有 level 级光，level=0 表示撤光。
 * 它同时就是「脏格」——桥接层拿 x/y/z 走正门 checkBlock，不需要解包 packed。
 */
public record CellChange(long packed, int x, int y, int z, int level) {
}
