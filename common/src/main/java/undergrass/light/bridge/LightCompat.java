package undergrass.light.bridge;

import dev.architectury.platform.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import undergrass.config.LightSettings;


import java.util.ArrayList;
import java.util.List;

/**
 * 静态真光照 / 移动光照的兼容回退：在模组加载就绪阶段检测一次，结果全程不变。
 *
 * - ACTIVE：自己管，手持发光物品由 LuminousItems + MinecraftLightBridge 登记。
 * - DELEGATED：装了专门的移动光源库 → **整个移动光照交给它**，我们自己的
 *   静态真光照整条关闭，和 DISABLED 动作完全一致（mixin 短路、表不 tick、
 *   不 flush、不 checkBlock、已登记光源全撤销）。只是原因/日志不同，便于排查。
 * - DISABLED：检测到引擎替换 / 不兼容模组，整条链路自动关，动作同上。
 *
 * 也就是说只有 ACTIVE 时 lightingEnabled() 才为 true；库接管后连花粉精灵
 * 都不再走我们的虚拟光表，光源完全由那个库负责，不出现两套光源并存。
 *
 * 只依赖已存在的 Architectury API 与 JDK，不新增任何依赖。
 */
public final class LightCompat {
    public enum Mode {
        ACTIVE, DELEGATED, DISABLED
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("UnderGrass/LightCompat");
    private static volatile Mode mode = Mode.ACTIVE;
    private static volatile String reason = "no conflicting mod detected";
    private static volatile String delegate = "";
    private static volatile LightSettings settings = LightSettings.load();

    private LightCompat() {
    }

    public static void init() {
        LightSettings cfg = LightSettings.load();
        settings = cfg;
        if (cfg.mode.equals("off")) {
            mode = Mode.DISABLED;
            reason = "mode=off in config/undergrass-light.properties";
        } else if (cfg.mode.equals("force")) {
            mode = Mode.ACTIVE;
            reason = "mode=force in config/undergrass-light.properties (detection bypassed)";
        } else {
            List<String> bad = loaded(cfg.incompatible);
            if (!bad.isEmpty()) {
                mode = Mode.DISABLED;
                reason = "incompatible mod(s): " + String.join(", ", bad);
            } else {
                List<String> libs = loaded(cfg.dynamicLights);
                if (!libs.isEmpty()) {
                    mode = Mode.DELEGATED;
                    delegate = String.join(", ", libs);
                    reason = "our lighting fully disabled, moving lights handed to " + delegate;
                } else {
                    mode = Mode.ACTIVE;
                }
            }
        }
        if (cfg.logDetection) {
            LOGGER.info("[UnderGrass] static lighting mode={} ({})", mode, reason);
        }
    }

    private static List<String> loaded(Iterable<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (Platform.isModLoaded(id)) {
                out.add(id);
            }
        }
        return out;
    }

    public static Mode mode() {
        return mode;
    }

    /** 整条虚拟光表 / mixin 是否允许工作；只有 ACTIVE 时为真。 */
    public static boolean lightingEnabled() {
        return mode == Mode.ACTIVE;
    }

    public static String reason() {
        return reason;
    }

    public static String delegate() {
        return delegate;
    }

    /** 启动期定死的配置快照；配置屏幕里改光照项需要重启生效。 */
    public static LightSettings settings() {
        return settings;
    }
}
