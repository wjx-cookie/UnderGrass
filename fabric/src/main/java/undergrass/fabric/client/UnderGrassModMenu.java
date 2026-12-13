package undergrass.fabric.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import undergrass.config.client.UnderGrassConfigScreen;

/**
 * Fabric 侧「模组菜单」集成：Mod Menu 会读取 fabric.mod.json 里的 modmenu
 * entrypoint，在模组列表给本 mod 加一个配置齿轮，点开就是我们的自绘配置屏幕。
 *
 * 零依赖：编译时用两个同名接口声明，运行时由 Mod Menu 自己提供；
 * 未安装 Mod Menu 时这个 entrypoint 根本不会被读取。
 */
@Environment(EnvType.CLIENT)
public final class UnderGrassModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new UnderGrassConfigScreen(parent);
    }
}
