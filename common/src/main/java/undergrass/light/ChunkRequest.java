package undergrass.light;

/** 区块加载重放请求，纯坐标，不带 MC 类型。 */
public record ChunkRequest(int x, int z) {
}
