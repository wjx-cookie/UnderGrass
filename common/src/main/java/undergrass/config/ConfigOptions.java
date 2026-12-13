package undergrass.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 两个自读 properties 配置文件的「选项清单」，纯 JDK、零依赖。
 *
 * 模组菜单里的配置屏幕只认这张表：每一项给出文件、键、默认值与一句说明，
 * 读时「默认值 + 文件覆盖」，写时整份 store 回去。新增配置项只要在这里加一行，
 * 屏幕会自动多出一行，不用改 GUI 代码。
 */
public final class ConfigOptions {
    public static final String LIGHT = "undergrass-light.properties";
    public static final String PORTAL = "undergrass-portal.properties";

    /** 屏幕上一句说明直接用 comment，不需要翻译键。 */
    public record Option(String file, String key, String def, String comment) {
    }

    public static final List<Option> OPTIONS = List.of(
            // ---- 光照回退 ----
            new Option(LIGHT, "mode", "auto", "auto / off / force"),
            new Option(LIGHT, "incompatible_mods",
                    "starlight,phosphor,starlight_neoforge,phosphor_neoforge,starlight_forge,phosphor_forge",
                    "mod ids that fully disable our lighting"),
            new Option(LIGHT, "dynamic_light_mods",
                    "lambdynlights,lambdynamiclights,dynamiclights,dynamic_light,lighty,heldlight,heldlightitems",
                    "mod ids that take over all moving lights"),
            new Option(LIGHT, "held_item_light", "true", "held glowing items emit light"),
            new Option(LIGHT, "held_item_level_cap", "15", "0..15 cap for held item light"),
            new Option(LIGHT, "water_extinction", "true", "water extinguishes water-sensitive sources"),
            new Option(LIGHT, "log_detection", "true", "log the detected lighting mode"),
            // ---- 沉浸式门 ----
            new Option(PORTAL, "immersive", "true", "master visual switch (gameplay stays on)"),
            new Option(PORTAL, "view_culling", "true", "view funnel culling"),
            new Option(PORTAL, "door_in_door_snapshots", "true", "per-door last captured picture"),
            new Option(PORTAL, "load_radius", "2", "strong-load funnel radius, in chunks"),
            new Option(PORTAL, "halo", "1", "funnel edge margin, in chunks"),
            new Option(PORTAL, "snapshot_refresh_ticks", "5", "live frame refresh interval"),
            new Option(PORTAL, "snapshot_width", "16", "snapshot width, 8..64"),
            new Option(PORTAL, "snapshot_height", "32", "snapshot height, 8..128"),
            new Option(PORTAL, "funnel_hold_ticks", "200", "ticket retention ticks"),
            new Option(PORTAL, "half_tick", "false", "far side block-ticking tickets"),
            new Option(PORTAL, "view_distance", "48", "max door draw distance"),
            new Option(PORTAL, "view_hold_millis", "400", "client view set hold, ms"),
            new Option(PORTAL, "inner_quad_scale", "0.14", "door-in-door quad half-size"),
            new Option(PORTAL, "inner_parallax", "0.35", "inner quad parallax factor"),
            new Option(PORTAL, "layer_attenuation", "0.72", "brightness decay per layer"),
            new Option(PORTAL, "cross_door_reach", "24", "reach for opening the far door"),
            new Option(PORTAL, "drop_spread", "0.8", "scatter radius of the dropped door item"),
            new Option(PORTAL, "player_break_window_millis", "5000", "player-break attribution window"),
            new Option(PORTAL, "reconcile_ticks", "5", "binding reconciliation interval"),
            new Option(PORTAL, "teleport_enabled", "true", "stepping into the open door teleports")
    );

    private ConfigOptions() {
    }

    public static Path path(String file) {
        return Paths.get("config", file);
    }

    /** 默认值打底，再叠加文件里的实际值；读不到文件就只有默认值。 */
    public static Properties defaults(String file) {
        Properties p = new Properties();
        for (Option option : OPTIONS) {
            if (option.file().equals(file)) {
                p.setProperty(option.key(), option.def());
            }
        }
        return p;
    }

    public static Map<String, Properties> loadAll() {
        Map<String, Properties> out = new LinkedHashMap<>();
        for (String file : List.of(LIGHT, PORTAL)) {
            Properties p = defaults(file);
            Path path = path(file);
            try {
                if (Files.exists(path)) {
                    try (InputStream in = Files.newInputStream(path)) {
                        p.load(in);
                    }
                }
            } catch (IOException ignored) {
                // 读不到就保持默认值。
            }
            out.put(file, p);
        }
        return out;
    }

    public static void saveAll(Map<String, Properties> all) {
        for (Map.Entry<String, Properties> entry : all.entrySet()) {
            Path path = path(entry.getKey());
            try {
                Files.createDirectories(path.getParent());
                try (OutputStream out = Files.newOutputStream(path)) {
                    entry.getValue().store(out, "UnderGrass " + entry.getKey());
                }
            } catch (IOException ignored) {
                // 写盘失败只影响持久化。
            }
        }
    }

    /** 首次运行把缺失的文件按选项清单写出来，模组菜单里一进来就能看见全部项。 */
    public static void ensureFiles() {
        for (String file : List.of(LIGHT, PORTAL)) {
            Path path = path(file);
            if (Files.exists(path)) {
                continue;
            }
            try {
                Files.createDirectories(path.getParent());
                try (OutputStream out = Files.newOutputStream(path)) {
                    defaults(file).store(out, "UnderGrass " + file);
                }
            } catch (IOException ignored) {
                // 写不出来就等具体配置类自己用默认值。
            }
        }
    }

    /** 屏幕分页用：按文件顺序展开成稳定列表。 */
    public static List<Option> visible() {
        return new ArrayList<>(OPTIONS);
    }
}
