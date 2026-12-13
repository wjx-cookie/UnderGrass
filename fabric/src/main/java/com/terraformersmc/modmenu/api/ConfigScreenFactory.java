package com.terraformersmc.modmenu.api;

import net.minecraft.client.gui.screens.Screen;

/**
 * 仅为编译期存在的接口声明（不打包、不是依赖）：Mod Menu 安装时由它自己提供同名类。
 * 这样 entrypoint 能实现 ModMenuApi，而 gradle 里一行依赖都不用加。
 */
@FunctionalInterface
public interface ConfigScreenFactory<T extends Screen> {
    T create(Screen parent);
}
