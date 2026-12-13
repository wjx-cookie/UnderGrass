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
 * - DELEGATED：装了专门的移动光源库，让它接管；我们不再登记手持光源，
 *   虚拟光表与唯一正门保留（表为空时 getEmission 的 max 不改变原版行为），
 *   将来花粉精灵实体仍可用同一套 API。
 * - DISABLED：检测到引擎替换 / 不兼容模组，整条链路自动关：mixin 短路、
 *   表不 tick、不 flush、不 checkBlock，已登记的光源一并撤销。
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

    private LightCompat() {
    }

    public static void init() {
        LightSettings cfg = LightSettings.load();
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
                    reason = "moving light delegated to " + delegate;
                } else {
                    mode = Mode.ACTIVE;
                }
            }
        }
        LOGGER.info("[UnderGrass] static lighting mode={} ({})", mode, reason);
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

    /** 整条虚拟光表 / mixin 是否允许工作；DISABLED 时全部短路。 */
    public static boolean lightingEnabled() {
        return mode != Mode.DISABLED;
    }

    /** 我们自己的「手持发光物品移动光源」是否登记；只有 ACTIVE 才登记。 */
    public static boolean movingLightActive() {
        return mode == Mode.ACTIVE;
    }

    public static String reason() {
        return reason;
    }

    public static String delegate() {
        return delegate;
    }
}
