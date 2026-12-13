package undergrass.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;

/**
 * 移动光照的回退策略配置：自读一个简单 properties，不引配置库、不引第三方 API。
 *
 * mode=auto 时会检测已加载的模组：命中「不兼容」名单就整条静态真光照自动关，
 * 命中「移动光源库」名单就把手持发光物品那一段交给它、我们不再登记光源。
 * 两个名单都能在配置文件里直接改，不用动代码。
 */
public final class LightSettings {
    private static final Path FILE = Paths.get("config", "undergrass-light.properties");

    private static final String DEFAULT_INCOMPATIBLE =
            "starlight,phosphor,starlight_neoforge,phosphor_neoforge,starlight_forge,phosphor_forge";
    private static final String DEFAULT_DYNAMIC =
            "lambdynlights,lambdynamiclights,dynamiclights,dynamic_light,lighty,heldlight,heldlightitems";

    public final String mode;
    public final Set<String> incompatible;
    public final Set<String> dynamicLights;

    private LightSettings(Properties p) {
        String m = p.getProperty("mode", "auto").trim().toLowerCase();
        mode = (m.equals("off") || m.equals("force")) ? m : "auto";
        incompatible = ids(p.getProperty("incompatible_mods", DEFAULT_INCOMPATIBLE));
        dynamicLights = ids(p.getProperty("dynamic_light_mods", DEFAULT_DYNAMIC));
    }

    public static LightSettings load() {
        Properties p = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (InputStream in = Files.newInputStream(FILE)) {
                    p.load(in);
                }
            } else {
                Files.createDirectories(FILE.getParent());
                p.setProperty("mode", "auto");
                p.setProperty("incompatible_mods", DEFAULT_INCOMPATIBLE);
                p.setProperty("dynamic_light_mods", DEFAULT_DYNAMIC);
                try (OutputStream out = Files.newOutputStream(FILE)) {
                    p.store(out, "UnderGrass static lighting fallback");
                }
            }
        } catch (IOException ignored) {
            // 读不到就用默认策略。
        }
        return new LightSettings(p);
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
}
