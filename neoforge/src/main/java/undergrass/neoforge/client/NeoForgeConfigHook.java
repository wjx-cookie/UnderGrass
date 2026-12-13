package undergrass.neoforge.client;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import undergrass.config.client.UnderGrassConfigScreen;

/**
 * NeoForge 内置模组列表的配置按钮：注册 IConfigScreenFactory 扩展点即可，
 * 不需要 Cloth Config / YACL / Mod Menu 之类任何第三方库。
 * 这个类只在客户端 dist 被加载，专用服不会碰到客户端 GUI 类。
 */
public final class NeoForgeConfigHook {
    private NeoForgeConfigHook() {
    }

    public static void register(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (client, parent) -> new UnderGrassConfigScreen(parent));
    }
}
