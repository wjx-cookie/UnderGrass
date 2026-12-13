package undergrass.config;

import java.util.Properties;

/**
 * 沉浸式门的配置开关：自读一个简单 properties 文件，不引任何配置库。
 *
 * 主开关只降视觉，不关玩法——绑定、破坏联动、传送、草下维度可用一律生效；
 * 关掉后退回到木板墙 + 原版维度切换。子项控制强加载、视线剔除、门级快照、
 * 画面视差、掉落与对账节奏。新增项统一登记在 ConfigOptions 里。
 */
public final class PortalConfig {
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
     * 方块实体与计划刻能跑、实体仍不 tick。独立选项，不挂交互兜底名义。
     */
    public final boolean halfTick;
    public final int viewDistance;
    public final int viewHoldMillis;
    public final float innerQuadScale;
    public final float innerParallax;
    public final float layerAttenuation;
    public final int crossDoorReach;
    public final float dropSpread;
    public final long playerBreakWindowMillis;
    public final int reconcileTicks;
    public final boolean teleportEnabled;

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
        viewDistance = clamp(intVal(p, "view_distance", 48), 4, 256);
        viewHoldMillis = clamp(intVal(p, "view_hold_millis", 400), 0, 5000);
        innerQuadScale = clamp(floatVal(p, "inner_quad_scale", 0.14F), 0.05F, 0.45F);
        innerParallax = clamp(floatVal(p, "inner_parallax", 0.35F), 0.0F, 1.0F);
        layerAttenuation = clamp(floatVal(p, "layer_attenuation", 0.72F), 0.1F, 1.0F);
        crossDoorReach = clamp(intVal(p, "cross_door_reach", 24), 1, 128);
        dropSpread = clamp(floatVal(p, "drop_spread", 0.8F), 0.0F, 4.0F);
        playerBreakWindowMillis = clamp(intVal(p, "player_break_window_millis", 5000), 0, 60000);
        reconcileTicks = clamp(intVal(p, "reconcile_ticks", 5), 1, 200);
        teleportEnabled = bool(p, "teleport_enabled", true);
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
        ConfigOptions.ensureFiles();
        return new PortalConfig(ConfigOptions.loadAll().get(ConfigOptions.PORTAL));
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

    private static float floatVal(Properties p, String key, float def) {
        try {
            return Float.parseFloat(p.getProperty(key, Float.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
