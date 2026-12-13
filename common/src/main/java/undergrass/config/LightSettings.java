package undergrass.config;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * 移动光照的回退策略配置：自读一个简单 properties，不引配置库、不引第三方 API。
 *
 * mode=auto 时会检测已加载的模组：命中「不兼容」名单就整条静态真光照自动关，
 * 命中「移动光源库」名单就整个交给它实现、我们自己的光照全关。
 * 两个名单都能在配置文件（或模组菜单里的配置屏幕）直接改，不用动代码。
 */
public final class LightSettings {
    public final String mode;
    public final Set<String> incompatible;
    public final Set<String> dynamicLights;
    public final boolean heldItemLight;
    public final int heldItemLevelCap;
    public final boolean waterExtinction;
    public final boolean logDetection;

    private LightSettings(Properties p) {
        String m = p.getProperty("mode", "auto").trim().toLowerCase();
        mode = (m.equals("off") || m.equals("force")) ? m : "auto";
        incompatible = ids(p.getProperty("incompatible_mods", def("incompatible_mods")));
        dynamicLights = ids(p.getProperty("dynamic_light_mods", def("dynamic_light_mods")));
        heldItemLight = bool(p, "held_item_light", true);
        heldItemLevelCap = clamp(intVal(p, "held_item_level_cap", 15), 0, 15);
        waterExtinction = bool(p, "water_extinction", true);
        logDetection = bool(p, "log_detection", true);
    }

    private static String def(String key) {
        for (ConfigOptions.Option option : ConfigOptions.OPTIONS) {
            if (option.key().equals(key)) {
                return option.def();
            }
        }
        return "";
    }

    public static LightSettings load() {
        Map<String, Properties> all = ConfigOptions.loadAll();
        // 首次运行把两份默认文件都写出来，模组菜单一进来就能看见全部项。
        ConfigOptions.ensureFiles();
        return new LightSettings(all.get(ConfigOptions.LIGHT));
    }

    private static Set<String> ids(String raw) {
        Set<String> out = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String id = part.trim().toLowerCase();
            if (!id.isEmpty()) {
                out.add(id);
            }
        }
        return Set.copyOf(out);
    }

    private static boolean bool(Properties p, String key, boolean d) {
        return Boolean.parseBoolean(p.getProperty(key, Boolean.toString(d)).trim());
    }

    private static int intVal(Properties p, String key, int d) {
        try {
            return Integer.parseInt(p.getProperty(key, Integer.toString(d)).trim());
        } catch (NumberFormatException e) {
            return d;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
