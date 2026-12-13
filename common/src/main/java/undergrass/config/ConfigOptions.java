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

    /**
     * 只列「玩家／服主真会去改」的开关：主功能开关、可接管策略、明显的性能档、
     * 以及会改变玩法的开关。内部常量（漏斗余量、快照尺寸、视差系数、对账周期、
     * 掉落散布、归属窗口等）一律不暴露，留在代码里，避免屏幕上堆一排没人动的数字。
     */
    public static final List<Option> OPTIONS = List.of(
            // ---- 光照 ----
            new Option(LIGHT, "mode", "auto", "auto / off / force"),
            new Option(LIGHT, "incompatible_mods",
                    "starlight,phosphor,starlight_neoforge,phosphor_neoforge,starlight_forge,phosphor_forge",
                    "mod ids that fully disable our lighting"),
            new Option(LIGHT, "dynamic_light_mods",
                    "lambdynlights,lambdynamiclights,dynamiclights,dynamic_light,lighty,heldlight,heldlightitems",
                    "mod ids that take over HELD-ITEM light only"),
            new Option(LIGHT, "held_item_light", "true", "held glowing items emit light"),
            new Option(LIGHT, "water_extinction", "true", "water extinguishes water-sensitive sources"),
            // ---- 沉浸式门 ----
            new Option(PORTAL, "immersive", "true", "master visual switch (gameplay stays on)"),
            new Option(PORTAL, "view_culling", "true", "view funnel culling"),
            new Option(PORTAL, "door_in_door_snapshots", "true", "per-door last captured picture"),
            new Option(PORTAL, "load_radius", "2", "strong-load funnel radius, in chunks"),
            new Option(PORTAL, "snapshot_refresh_ticks", "5", "live frame refresh interval"),
            new Option(PORTAL, "half_tick", "false", "far side block-ticking tickets"),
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
