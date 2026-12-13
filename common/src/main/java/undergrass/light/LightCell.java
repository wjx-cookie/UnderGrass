package undergrass.light;

/** 聚合器的一格输入：已按格汇总，与实体数量脱钩。纯 Java，不碰 MC。 */
public record LightCell(long packed, int x, int y, int z, int level, int sources) {
}
