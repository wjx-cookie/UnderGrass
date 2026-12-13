package com.terraformersmc.modmenu.api;

/**
 * 仅为编译期存在的接口声明（不打包、不是依赖）：Mod Menu 安装时由它自己提供同名类。
 * 只声明我们用到的方法，其余默认方法由 Mod Menu 的真实接口提供。
 */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return null;
    }
}
