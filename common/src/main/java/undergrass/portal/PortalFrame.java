package undergrass.portal;

/**
 * 一张门画面 + 拍下它时的相机位姿（yaw / pitch，度）。
 * 客户端用「当前相机 − 拍摄位姿」把 UV 平移回去，让历史帧贴在当前视角上
 * 不穿帮；这比固定 UV 的贴图更接近「小门里面看出去的视角」。
 */
public record PortalFrame(byte[] rgba, float yaw, float pitch) {
    public static final PortalFrame EMPTY = new PortalFrame(new byte[0], 0.0F, 0.0F);

    public boolean empty() {
        return rgba.length == 0;
    }
}
