package undergrass.config;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * 花粉精灵的可调数值。单独一份自读 properties，不进模组菜单屏幕
 * （屏幕只暴露「有用的设置项」），但服主可手改、加模组不用重编译。
 */
public final class SpriteSettings {
    private static final Path FILE = Paths.get("config", "undergrass-sprite.properties");

    public final double nightRadius;
    public final double circleRadius;
    public final double avoidRadius;
    public final double lowRepAvoidRadius;
    public final int reputationThreshold;
    public final int reputationBreakNest;
    public final int reputationHurtSprite;
    public final int reputationRecoveryTicks;
    public final int maxPerNest;
    public final int splitIntervalTicks;
    public final int growthTicks;
    public final double nestSearchRadius;
    public final boolean waterKillsUntamed;

    private static volatile SpriteSettings current = load();

    private SpriteSettings(Properties p) {
        nightRadius = dbl(p, "night_radius", 12.0D, 2.0D, 64.0D);
        circleRadius = dbl(p, "circle_radius", 3.0D, 1.0D, 16.0D);
        avoidRadius = dbl(p, "avoid_radius", 8.0D, 2.0D, 32.0D);
        lowRepAvoidRadius = dbl(p, "low_rep_avoid_radius", 12.0D, 2.0D, 48.0D);
        reputationThreshold = integer(p, "reputation_threshold", -20, -1000, 0);
        reputationBreakNest = integer(p, "reputation_break_nest", -10, -1000, 0);
        reputationHurtSprite = integer(p, "reputation_hurt_sprite", -6, -1000, 0);
        reputationRecoveryTicks = integer(p, "reputation_recovery_ticks", 1200, 20, 1000000);
        maxPerNest = integer(p, "max_per_nest", 3, 1, 16);
        splitIntervalTicks = integer(p, "split_interval_ticks", 600, 20, 1000000);
        growthTicks = integer(p, "growth_ticks", 12000, 20, 10000000);
        nestSearchRadius = dbl(p, "nest_search_radius", 8.0D, 2.0D, 32.0D);
        waterKillsUntamed = bool(p, "water_kills_untamed", true);
    }

    public static SpriteSettings get() {
        return current;
    }

    public static void reload() {
        current = load();
    }

    private static SpriteSettings load() {
        Properties p = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (InputStream in = Files.newInputStream(FILE)) {
                    p.load(in);
                }
            }
        } catch (Exception ignored) {
            // 读不到就全用默认值，不让配置问题拖垮启动
        }
        return new SpriteSettings(p);
    }

    private static int integer(Properties p, String key, int def, int lo, int hi) {
        try {
            return Math.max(lo, Math.min(hi,
                    Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double dbl(Properties p, String key, double def, double lo, double hi) {
        try {
            return Math.max(lo, Math.min(hi,
                    Double.parseDouble(p.getProperty(key, Double.toString(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        return Boolean.parseBoolean(p.getProperty(key, Boolean.toString(def)).trim());
    }
}
