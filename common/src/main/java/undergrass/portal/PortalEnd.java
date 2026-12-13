package undergrass.portal;

/**
 * 一扇门的身份：维度 id + 下半格打包坐标 + 水平朝向序号。
 * 纯逻辑，只存 long / int / String，不碰 MC 内部类；与 BlockPos.asLong() 的
 * 编码保持一致，由桥接层负责拆解和组装。
 */
public record PortalEnd(String dim, long packed, int facing) {
    /** 存档与同步包里用的稳定 key。 */
    public String key() {
        return dim + "|" + packed + "|" + facing;
    }

    public static PortalEnd parse(String key) {
        String[] parts = key.split("\\|", -1);
        if (parts.length != 3) {
            return null;
        }
        try {
            return new PortalEnd(parts[0], Long.parseLong(parts[1]), Integer.parseInt(parts[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
