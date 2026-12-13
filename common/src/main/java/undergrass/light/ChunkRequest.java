package undergrass.light;

/** 区块加载重放请求：必须带 Level，避免把 A 维度同坐标的虚拟光重放到 B 维度。 */
public record ChunkRequest(String levelKey, int x, int z) {
}
