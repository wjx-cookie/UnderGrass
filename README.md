# UnderGrass

**A microscopic world inside a grass block.** Shrink down into the space between
the fibres, soil grains and roots of a single grass block.

> Early development, not released. "What works now" describes what actually
> exists in this source tree; [Status & roadmap](#status--roadmap) records the
> design that is not implemented yet.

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

### The pollen block & bottle

- `undergrass:pollen` is a nest block. It borrows **only the model** of the heavy
  core (8×8 single-face texture, `cube_all`) and has gravity on its own. It
  cannot be broken, and placing a block onto it replaces it directly.
- Hand-drawn-by-the-author pollen texture is **not** used here — the finalized
  8×8 pale-yellow texture with three shades and random noise pixels is bundled
  under `textures/block/pollen.png`.
- A glass bottle right-clicks the pollen block to collect it into a
  `undergrass:pollen_bottle`, which can pour the pollen back out, like mining and
  re-placing a beehive. Pouring returns a glass bottle.
- Nest occupancy strictly follows the vanilla `BeehiveBlockEntity` `Bees` list
  (`entity_data` / `ticks_in_hive` / `min_ticks_in_hive`) and travels with the
  bottle's `BLOCK_ENTITY_DATA`, so occupants already inside are taken along
  while ones outside are left alone. The block also carries a horizontal
  `facing` like a beehive, for releasing occupants from the front later. The
  pollen sprite entity itself is **not implemented yet**.
- The pollen bottle is listed in the Building Blocks creative tab; the pollen
  block has no item form.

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

**The pollen line comes before everything else.** After it, the order is:
grass-tree blocks → hand-drawn textures → a placeholder biome → tree features →
structures. The **pollen block and pollen bottle are already implemented** (see
"What works now"); everything else below is design only, not in the code yet.

### Pollen line (highest priority)

- **Flower "tree"**: a second tree-scale feature next to the grass tree. Its stem
  reuses the grass stem, so there is no separate flower-stem block. **Petals and
  filaments are deliberately left undefined for now.**
- **Pollen block**: the nest of the pollen sprite, generated together with the
  flower tree and sitting on top of the filament. It borrows **only the model**
  of the heavy core — no hardness, piston behaviour, sounds or rarity inherited —
  but it does have gravity. It cannot be broken; placing a block onto it replaces
  it directly.
- **Pollen bottle**: a glass bottle collects the pollen block into a **pollen
  bottle**, which can pour the pollen back out, like mining and
  re-placing a beehive. A reversible move, not a consumable.
- **Pollen sprite**: roughly on the level of an allay — small, friendly, flying,
  with its own simple interaction. Its link to the pollen block follows the
  **bee ↔ beehive** relation exactly: a homing creature that recognises, enters
  and leaves its nest, with occupancy handled the vanilla `BeehiveBlockEntity`
  way. Bee behaviours such as gathering nectar, pollination, honey production
  and anger are explicitly **excluded**. It is active at night and stays in the
  nest during the day. Bottling the pollen takes along the sprites already
  inside; ones still outside stay where they are.

### Grass tree

"**The tree is grass, the grass is the tree**": following vanilla tree
conventions, the sapling is a grass sprout, stems are logs, leaves are leaves,
with a stripped grass stem and grass seeds growing on seeding grass. Natural
small grass trees only for now; 2×2 four-sprout growing and large grass trees
(with lignified stem / grass core) are shelved.

Deliberately **not** in this version: dimension entrance / teleporting, any
biome, crafting recipes, dimension visual effects, petal and filament shapes,
and mob code (designs are being revealed one at a time — the pollen sprite is
the first, and it has no code yet).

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

**花粉线第一批**：花粉方块（8×8 鹅黄三色噪点贴图已定稿；只借沉重核心模型、有重力、不可破坏、放方块直接替换）、花粉瓶（玻璃瓶装、可再倒出、类似挖/放蜂巢）。巢内占用数据按原版蜂巢 Bees 口径随瓶搬运：已在巢内的带走、外面的不走；花粉精灵实体尚未实现。

**维度** `undergrass:undergrass`：维度类型照主世界，地形设置自写（无海洋只有池塘、纯草地表、起伏不过于平也不壮观、比主世界略碎）；**暂时没有任何群系**，地表一根草都没有，可用 `/execute in` 测试。

**贴图**：粒子为自定义，门为橡木门占位，其余由作者后期手画。

**下一步（仅设计，未写码）**：**花粉线优先于其他一切**——「花」（树，茎复用草茎）、花粉方块（只借沉重核心模型、有重力、不可破坏、放方块直接替换、随花树长在花丝上）、花粉瓶（玻璃瓶装、可再倒出，类似挖/放蜂巢）、花粉精灵（悦灵档位；与花粉方块严格按蜜蜂↔蜂巢的归巢关系，不抄采蜜授粉等；夜出昼归；装瓶时巢内的带走、外面的不走）。花瓣、花丝暂不定型；草树体系与大型草仍在后面/搁置。

**构建**：`./gradlew build`，GitHub Actions 在 push / PR / 手动触发时做轻量编译（约 1 分钟）。编译绿只代表 Java 能编，数据包、模型贴图与地形错误必须进游戏才能发现。
