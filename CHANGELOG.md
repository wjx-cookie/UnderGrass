# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Project skeleton for Fabric and NeoForge on Minecraft 1.21.1.
- Shrinking Door chain: bone meal on vanilla tall grass three times grows a custom door; 8/24/64 spore particles, click decay persisted in a block entity (one step per 5 minutes), reverting to vanilla grass at zero.
- One-way door (Doraemon-style): a permanent near-zero-thickness (1px) back plane on the leaf's opposite (`facing`) side blocks that side completely, while the vanilla door leaf still opens and closes; its collision is added to shape / collision shape / interaction shape without eating the door cell's interior space. A `shrink_door_back` multipart model uses the vanilla oak plank texture as a placeholder, with a centre face plus four thin side faces / frame edges in the same 1px layer, split into five non-overlapping pieces strictly inside the 16³ block grid (nothing sticks out of the cell, no coplanar face overlap → no z-fighting flicker), visual only. Seeing through the door, cross-door interaction, paired-door binding and the teleport are not implemented yet.
- The grass-to-door conversion now also works in `undergrass:undergrass` (same rules as the Overworld).
- Vanilla-style drops: door item with a `half=lower` loot table (no crafting recipe), custom tall grass loot table following `tall_grass`; creative tab entries on both loaders.
- Custom spore particle and texture; oak door textures as placeholders.
- `undergrass:undergrass` dimension with self-authored noise settings `undergrass:micro`: no oceans (only small ponds), pure grass surface over dirt, gentle relief, slightly broken ground, no biomes yet. The dimension entrance is being built up step by step (one-way door first).
- Pollen line, first batch: `undergrass:pollen` nest block (finalized 8×8 pale-yellow three-shade texture, heavy-core model borrowed, gravity, unbreakable, replaced directly by placement) and `undergrass:pollen_bottle` (glass bottle collects it and pours it back, returning a glass bottle). Nest occupancy follows the vanilla `BeehiveBlockEntity` `Bees` list (`entity_data` / `ticks_in_hive` / `min_ticks_in_hive`) and travels as `BLOCK_ENTITY_DATA`; the block carries a horizontal `facing` like a beehive. The pollen sprite entity is not implemented yet.
- Pollen line, second batch: heavy-core model copied into our own `models/block/pollen.json` (no vanilla `parent`); `texture_size` and all six UVs rewritten for the as-is 8×8 finalized texture — the original's 16×16 sheet was only needed for its three distinct side/top/bottom textures. Empty-hand left-click removes the pollen directly and releases nest occupants from any of the six directions, skipping sides with a collision shape. `undergrass:pollen_dust` uses an 8×8 sprite with a single honey-yellow irregular dust mote (multiple motes = multiple particle instances), with providers on both loaders; it is event-only rather than ambient, puffing up when the pollen is removed, bottled, poured back out, or landed on / jumped on by an entity. Motion: short lift, damped low-frequency sideways drift, very slow fall (gravity 0.0002), and a shrink-out over the last third of a 4–8 s life.
- Pollen dust, per-case motion: four particle types (`pollen_dust`, `pollen_dust_bottle`, `pollen_dust_pour`, `pollen_dust_step`) share one 8×8 honey-yellow sprite but get distinct profiles from `PollenDustFx.Mode` — count, spread, launch height, speed, lifetime, gravity, lift, sideways drift and shrink onset. Break = widest/longest, bottle = tight upward pull, pour = downward settle, step = low fast flat puff (8 on landing, 2 per occasional step).
- Static true lighting (zero new dependencies): an in-memory, per-Level virtual light table indexed by packed cell rather than by entity, with neighbouring-cell aggregation and hysteresis (merge radius 2 / 4 occupants / split radius 4). A single common mixin makes `BlockLightEngine#getEmission` return `max(vanilla, table)`; another marks cells dirty on chunk light-source propagation. A 4-tick batch window commits the diff through the only front door, `level.getLightEngine().checkBlock`; nibbles, propagation and light packets stay vanilla. Source disappearance, dimension changes, chunk load replay and restarts are reconciled from ticks with zero save residue.
- Bonus held-item moving light: a player becomes a true light source only while holding a light-emitting item (main or offhand, brightest wins). Item levels follow the vanilla brightness of the placed block (15 / 14 / 10 / 7 / …) as in existing dynamic-light mods and datapacks, with a small table for items whose default block state is unlit or which place no block; putting the item away removes the light and switching items changes its level. Only crossing a cell or changing level produces an update. Also the first real consumer of the lighting pipeline (check F3's B value) and the API the future pollen sprite will use.
- Lighting audit pass: server-only `ServerLevel` key capture (client engine relies on light packets), `require=1` on all injections, level-scoped chunk replay requests, non-destructive request draining, aggregation-diff priority over table replay, replaced `lastCoords` instead of accumulating, a static fast path when sources don't change, `dropLevel` clearing aggregator state, and a ledger guard against level-0 sources polluting aggregation.
- Lighting performance pass: spatial-hash buckets (27 neighbour buckets) replace the O(n²) connectivity scan in the aggregator; chunk replay uses a per-chunk index instead of scanning the whole emission table; source versions are per-Level so an unchanged dimension skips aggregation entirely; chunk-load requests are skipped for dimensions with no virtual light; luminous item levels are cached per Item; `getEmission` skips the table lookup when vanilla emission already equals 15. Static sources still produce zero updates.
- Underwater extinction helper reserved for the pollen sprite: a water-sensitive source whose own cell holds water (including flowing water) resolves to level 0 and is deregistered, matching existing dynamic-light mods. Held items do not use it; the sprite will consult it on throttled ticks and only touch the table on level/cell changes.
- GitHub Actions lightweight build on push, PR and manual dispatch.

### Fixed

- 1.21.1 compile issues: `SimpleParticleType` constructor access, `BushBlock.codec()`, `DoorBlock` constructor order, and Fabric creative-tab `accept(ItemLike)`.

## [0.1.0] - 未发布

初始版本占位，尚未发布。

[Unreleased]: https://github.com/wjx-cookie/UnderGrass/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/wjx-cookie/UnderGrass/releases/tag/v0.1.0
