package undergrass.portal;

/**
 * 一对两两绑定的门。A↔B 一对一、互相绑定。
 * 每扇门各绑一张「上次拍的图」——上次离开 / 穿越它时对面那层画面的快照，
 * 于是「门中门」的回环被各自的历史快照截断，不再开第二层窗口、不递归。
 */
public final class PortalPair {
    private final PortalEnd a;
    private final PortalEnd b;
    private byte[] snapshotA = new byte[0];
    private byte[] snapshotB = new byte[0];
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
        return a.equals(end) ? snapshotA : snapshotB;
    }

    public long snapshotTime(PortalEnd end) {
        return a.equals(end) ? snapshotTimeA : snapshotTimeB;
    }

    /** 每门独立覆盖自己的历史快照；同格碰撞时只在自己的那一端生效。 */
    public void putSnapshot(PortalEnd end, byte[] bytes, long time) {
        if (a.equals(end)) {
            snapshotA = bytes;
            snapshotTimeA = time;
        } else if (b.equals(end)) {
            snapshotB = bytes;
            snapshotTimeB = time;
        }
    }
}
