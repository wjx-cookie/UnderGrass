# UnderGrass

A Minecraft mod that adds a new dimension beneath the grass.

> 占位描述：此处目前是通用占位文案，等维度内容确定后再替换，不影响构建与发布。

## Supported platforms

| | |
|---|---|
| Minecraft | `1.21.1` |
| Loaders | Fabric, NeoForge |
| Java | 21 |
| Toolchain | Architectury Loom + Architectury API |

Two jars are produced — one for Fabric and one for NeoForge. There is no single "universal" jar.

## Build

```bash
./gradlew build
```

Artifacts land in `fabric/build/libs/` and `neoforge/build/libs/`.
To launch a development client: `./gradlew :fabric:runClient` and `./gradlew :neoforge:runClient`.

## License

**GPL-3.0-or-later.** See [LICENSE](LICENSE).

Copyright (c) 2026 wjx-cookie

The license covers the source code. Artwork, sounds and other assets, once added, will be licensed separately.

## Links

- Source: https://github.com/wjx-cookie/UnderGrass
- Issues: https://github.com/wjx-cookie/UnderGrass/issues

---

中文说明：本项目采用 Architectury 多加载器结构，`common/` 放共用逻辑，`fabric/` 与 `neoforge/` 各放入口与平台适配。模组 ID 与 Java 包名均为 `undergrass`。
