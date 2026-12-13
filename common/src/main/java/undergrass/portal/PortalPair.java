package undergrass.portal;

/**
 * 一对两两绑定的门。A↔B 一对一、互相绑定。
 * 每扇门各绑一张「上次拍的图」——上次离开 / 穿越它时对面那层画面的快照，
 * 于是「门中门」的回环被各自的历史快照截断，不再开第二层窗口、不递归。
 * 快照连同拍摄时的相机位姿一起存，客户端据此校正小门里的视角。
 */
public final class PortalPair {
    private final PortalEnd a;
    private final PortalEnd b;
    private PortalFrame frameA = PortalFrame.EMPTY;
    private PortalFrame frameB = PortalFrame.EMPTY;
    private long snapshotTimeA;
    private long snapshotTimeB;

    public PortalPair(PortalEnd a, PortalEnd b) {
        this.a = a;
        this.b = b;
    }

    public PortalEnd a() {
        return a;
    }

    public PortalEnd b() {
        return b;
    }

    /** 给定一端返回另一端；不属于这对则返回 null。 */
    public PortalEnd other(PortalEnd end) {
        if (a.equals(end)) {
            return b;
        }
        if (b.equals(end)) {
            return a;
        }
        return null;
    }

    public byte[] snapshot(PortalEnd end) {
        return a.equals(end) ? frameA.rgba() : frameB.rgba();
    }

    public float snapshotYaw(PortalEnd end) {
        return a.equals(end) ? frameA.yaw() : frameB.yaw();
    }

    public float snapshotPitch(PortalEnd end) {
        return a.equals(end) ? frameA.pitch() : frameB.pitch();
    }

    public long snapshotTime(PortalEnd end) {
        return a.equals(end) ? snapshotTimeA : snapshotTimeB;
    }

    /** 每门独立覆盖自己的历史快照；同格碰撞时只在自己的那一端生效。 */
    public void putSnapshot(PortalEnd end, PortalFrame frame, long time) {
        if (a.equals(end)) {
            frameA = frame;
            snapshotTimeA = time;
        } else if (b.equals(end)) {
            frameB = frame;
            snapshotTimeB = time;
        }
    }
}
