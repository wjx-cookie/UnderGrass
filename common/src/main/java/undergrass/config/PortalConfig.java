package undergrass.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * 沉浸式门的配置开关：自读一个简单 properties 文件，不引任何配置库。
 *
 * 主开关只降视觉，不关玩法——绑定、破坏联动、传送、草下维度可用一律生效；
 * 关掉后退回到木板墙 + 原版维度切换。子项控制强加载、视线剔除与门级快照。
 */
public final class PortalConfig {
    private static final Path FILE = Paths.get("config", "undergrass-portal.properties");
    private static volatile PortalConfig INSTANCE = load();

    public final boolean immersive;
    public final boolean viewCulling;
    public final boolean doorInDoorSnapshots;
    public final int loadRadius;
    public final int halo;
    public final int snapshotRefreshTicks;
    public final int snapshotWidth;
    public final int snapshotHeight;
    /** 漏斗票 / 视图集滞留多少 tick：命中只续期，不增删。 */
    public final int funnelHoldTicks;
    /**
     * 「半走时」：对面的票从半径 0 升到半径 1（block-ticking 级，32），
     * 方块实体与计划刻能跑、实体仍不 tick。给隔着门与对面方块交互兜底。
     */
    public final boolean halfTick;

    private PortalConfig(Properties p) {
        immersive = bool(p, "immersive", true);
        viewCulling = bool(p, "view_culling", true);
        doorInDoorSnapshots = bool(p, "door_in_door_snapshots", true);
        loadRadius = clamp(intVal(p, "load_radius", 2), 0, 8);
        halo = clamp(intVal(p, "halo", 1), 0, 4);
        snapshotRefreshTicks = clamp(intVal(p, "snapshot_refresh_ticks", 5), 1, 200);
        snapshotWidth = clamp(intVal(p, "snapshot_width", 16), 8, 64);
        snapshotHeight = clamp(intVal(p, "snapshot_height", 32), 8, 128);
        funnelHoldTicks = clamp(intVal(p, "funnel_hold_ticks", 200), 0, 6000);
        halfTick = bool(p, "half_tick", false);
    }

    public static PortalConfig get() {
        return INSTANCE;
    }

    public static void reload() {
        INSTANCE = load();
    }

    /** 一张门级快照的最大字节数，防止包体异常膨胀。 */
    public int maxSnapshotBytes() {
        return snapshotWidth * snapshotHeight * 4 + 16;
    }

    private static PortalConfig load() {
        Properties p = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (InputStream in = Files.newInputStream(FILE)) {
                    p.load(in);
                }
            } else {
                Files.createDirectories(FILE.getParent());
                p.setProperty("immersive", "true");
                p.setProperty("view_culling", "true");
                p.setProperty("door_in_door_snapshots", "true");
                p.setProperty("load_radius", "2");
                p.setProperty("halo", "1");
                p.setProperty("snapshot_refresh_ticks", "5");
                p.setProperty("snapshot_width", "16");
                p.setProperty("snapshot_height", "32");
                p.setProperty("funnel_hold_ticks", "200");
                p.setProperty("half_tick", "false");
                try (java.io.OutputStream out = Files.newOutputStream(FILE)) {
                    p.store(out, "UnderGrass portal settings");
                }
            }
        } catch (IOException ignored) {
            // 读不到配置就用默认值，不影响玩法。
        }
        return new PortalConfig(p);
    }

    private static boolean bool(Properties p, String key, boolean def) {
        return Boolean.parseBoolean(p.getProperty(key, Boolean.toString(def)).trim());
    }

    private static int intVal(Properties p, String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
