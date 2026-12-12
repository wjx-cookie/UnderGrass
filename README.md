# UnderGrass

**A microscopic world inside a grass block.** Shrink down into the space between
the fibres, soil grains and roots of a single grass block.

> Early development, not released. Everything below describes what actually
> exists in this source tree; see [Status & roadmap](#status--roadmap) for what
> is deliberately not there yet.

## Supported platforms

| | |
|---|---|
| Minecraft | `1.21.1` |
| Loaders | Fabric, NeoForge |
| Java | 21 |
| Toolchain | Architectury Loom + Architectury API `13.0.11` |
| Mod version | `0.1.0` |

Two jars are produced — one for Fabric and one for NeoForge. There is no single
"universal" jar.

## What works now

### The Shrinking Door chain

- Hold bone meal and right-click **vanilla two-block tall grass** (either half
  counts, resolved to the lower half). The first click upgrades that plant to a
  custom tall grass with a block entity.
- Each click adds one to the counter, consumes one bone meal, and sends
  **8 / 24 / 64** custom spore particles to nearby players. On the **third**
  click the whole plant becomes a custom door, facing the player and initially
  closed.
- The block entity stores the counter and a timestamp; decay is recomputed from
  real time, **-1 every 5 minutes**, and at zero a scheduled tick reverts the
  plant to vanilla tall grass.
- The event interrupts vanilla bone-meal behaviour, so no accidental growth.

The door is currently **an ordinary door with no teleport logic** and is **not**
the entrance to the dimension. The entrance is still undecided.

### Drops (vanilla door convention)

- `undergrass:shrink_door` has a `BlockItem`; its loot table follows
  `oak_door`: `survives_explosion` pool condition plus a `block_state_property`
  check for `half=lower`, so only the lower half drops the item.
- No crafting recipe: the door is only obtained from the grass conversion chain
  or by breaking one. It is listed in the Building Blocks creative tab.
- The custom tall grass loot table follows `tall_grass` (two pools, shears drop
  two `short_grass`, otherwise a chance of wheat seeds).
- Upper/lower half break linkage comes from `DoorBlock` itself, no custom code.

### The dimension `undergrass:undergrass`

- `dimension_type` matches the overworld (skylight, day/night, `min_y -64`,
  `height 384`, coordinate scale 1.0). No sky/lighting customisation yet.
- Terrain uses a **self-authored noise settings** file, `undergrass:micro`:
  generation height 256 (-64~192) with empty space above the terrain, no oceans
  (sea level at the bottom, aquifers and ore veins off), only small scattered
  ponds, a pure grass-block surface over dirt, gentle but not flat relief, and
  slightly more broken ground than the overworld. World generation is therefore
  not a copy of the overworld.
- **No biomes yet**: a fixed empty biome (`minecraft:the_void`) is a placeholder,
  so the surface has no plants or decorations at all.
- To check it in game: `/execute in undergrass:undergrass run tp @s 0 120 0`,
  then confirm the dimension id in F3. Dimension types load only on server
  start — changing them needs a restart, `/reload` does not refresh them.
- Door textures are **vanilla oak placeholders**; the spore particle uses its own
  texture. All other artwork (including the planned grass-tree blocks) will be
  hand-drawn later.

## Build

```bash
./gradlew build
```

Artifacts land in `fabric/build/libs/` and `neoforge/build/libs/`.
To launch a development client: `./gradlew :fabric:runClient` and
`./gradlew :neoforge:runClient`.

GitHub Actions runs a lightweight build on push, on PR and via manual dispatch;
with dependencies cached it finishes in about a minute. **A green build only
proves the Java compiles and the jars package** — dimension JSON, loot tables,
blockstates, models and textures are loaded at runtime and are not verified by CI.
Terrain-settings errors in particular will only show up as a startup crash in
game, so a local `runClient` pass is still needed for the real feel.

## Status & roadmap

Planned order: add the grass-tree blocks (grass sprout / grass stem / stripped
grass stem / grass leaves / grass seed, following the vanilla tree conventions),
hand-drawn textures, a placeholder biome, tree features, then structures. The
grass-tree idea is "**the tree is grass, the grass is the tree**": the sapling is
a grass sprout, stems are logs and leaves are leaves.

Deliberately **not** in this version: dimension entrance / teleporting, mobs,
crafting recipes, large grass trees, dimension visual effects, and any biome.

## License

**GPL-3.0-or-later.** See [LICENSE](LICENSE).

Copyright (c) 2026 wjx-cookie

The license covers the source code. Artwork, sounds and other assets, once added,
will be licensed separately.

## Links

- Source: https://github.com/wjx-cookie/UnderGrass
- Issues: https://github.com/wjx-cookie/UnderGrass/issues

---

### 中文说明

本项目是 **草方块里的微观世界**（玩家缩小进入一块草方块内部），不是地下/洞穴世界，尚未发布。

采用 Architectury 多加载器结构：`common/` 放共用逻辑，`fabric/` 与 `neoforge/` 各放入口与平台适配；模组 ID 与 Java 包名均为 `undergrass`。

**当前可用**：骨粉右键原版两格高草 3 次变成「缩小之门」（粒子 8/24/64、每 5 分钟 -1、归 0 变回高草）；门按原版门惯例只有下半格掉落自身，无合成配方。**门不传送，也不是维度入口**，入口方式待定。

**维度** `undergrass:undergrass`：维度类型照主世界，地形设置自写（无海洋只有池塘、纯草地表、起伏不过于平也不壮观、比主世界略碎）；**暂时没有任何群系**，地表一根草都没有，可用 `/execute in` 测试。

**贴图**：粒子为自定义，门为橡木门占位，其余由作者后期手画。

**构建**：`./gradlew build`，GitHub Actions 在 push / PR / 手动触发时做轻量编译（约 1 分钟）。编译绿只代表 Java 能编，数据包、模型贴图与地形错误必须进游戏才能发现。
