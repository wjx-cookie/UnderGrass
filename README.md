# UnderGrass

**A microscopic world inside a grass block.** Shrink down into the space between
the fibres, soil grains and roots of a single grass block.

> Early development, not released. "What works now" describes what actually
> exists in this source tree; [Status & roadmap](#status--roadmap) records the
> design that is not implemented yet.

## Contents

- [Supported platforms](#supported-platforms)
- [Project layout and file locations](#project-layout-and-file-locations)
- [Build](#build)
- [What works now](#what-works-now)
- [Configuration](#configuration)
- [Status & roadmap](#status--roadmap)
- [中文说明](#中文说明)
- [License](#license)
- [Links](#links)

## Supported platforms

| | |
|---|---|
| Minecraft | [Java Edition 1.21.1](https://minecraft.wiki/w/Java_Edition_1.21.1) |
| Loaders | [Fabric](https://fabricmc.net/), [NeoForge](https://neoforged.net/) |
| Java | 21 |
| Toolchain | [Architectury Loom](https://github.com/architectury/architectury-loom) + [Architectury API](https://github.com/architectury/architectury-api) `13.0.11` |
| Mod version | `0.1.0` |

Two jars are produced — one for Fabric and one for NeoForge. There is no single
"universal" jar.

## Project layout and file locations

Architectury multi-loader layout: `common/` holds shared logic and **all shared
assets**, `fabric/` and `neoforge/` hold only entry points, platform adapters
and client-side registration hooks.

### Where the compile-time dependency goes

The only optional / compile-time dependency is [Mod Menu](https://modrinth.com/mod/modmenu)'s API on Fabric (for
the config gear icon). It lives in exactly three places:

| What | Where |
|---|---|
| `modCompileOnly "com.terraformersmc:modmenu:$rootProject.modmenu_version"` | [`fabric/build.gradle`](fabric/build.gradle), `dependencies { }` |
| [Terraformers maven](https://maven.terraformersmc.com/releases/) | [`fabric/build.gradle`](fabric/build.gradle), `repositories { }` |
| `modmenu_version = 11.0.5` | root [`gradle.properties`](gradle.properties) |

The matching runtime wiring is `entrypoints.modmenu` and `custom.modmenu` in
[`fabric/src/main/resources/fabric.mod.json`](fabric/src/main/resources/fabric.mod.json). Mod Menu supplies the real
interfaces when installed; with it absent the entrypoint is never read. It is
**not** a runtime dependency and is **not** listed under `depends`. NeoForge
needs no extra dependency — it uses the built-in `IConfigScreenFactory`
extension point on the client dist.

### Where model / texture files go

All resources shared by both loaders live under
[`common/src/main/resources/assets/undergrass/`](common/src/main/resources/assets/undergrass/):

| Path | Contents |
|---|---|
| [`models/block/`](common/src/main/resources/assets/undergrass/models/block/), [`models/item/`](common/src/main/resources/assets/undergrass/models/item/) | block / item model JSON |
| [`textures/block/`](common/src/main/resources/assets/undergrass/textures/block/), [`textures/item/`](common/src/main/resources/assets/undergrass/textures/item/), [`textures/particle/`](common/src/main/resources/assets/undergrass/textures/particle/) | matching textures |
| [`blockstates/`](common/src/main/resources/assets/undergrass/blockstates/), [`particles/`](common/src/main/resources/assets/undergrass/particles/), [`lang/`](common/src/main/resources/assets/undergrass/lang/) | state definitions, particle defs, translations |

Data-driven files (dimension, dimension_type, biome, placed_feature,
noise_settings, loot_table, tags) live under
[`common/src/main/resources/data/undergrass/`](common/src/main/resources/data/undergrass/) and
[`common/src/main/resources/data/minecraft/tags/`](common/src/main/resources/data/minecraft/tags/).

For the **pollen sprite** the artwork goes into a new
`textures/entity/` directory — e.g. `pollen_sprite.png` and, if the glow is a
separate layer, `pollen_sprite_emissive.png`; the bottled item uses
`textures/item/pollen_sprite_bottle.png` plus
`models/item/pollen_sprite_bottle.json`. **Entity models are not
`models/block`-style JSON**: in 1.21.1 the geometry is built in Java with
`ModelPart` (or via an entity model loader). For now it **copies, not references**,
the vanilla allay: `PollenSpriteModel.createBodyLayer()` **contains a verbatim
copy** of 1.21.1 `AllayModel#createBodyLayer` (all seven parts, UVs,
`CubeDeformation` and `PartPose` values) baked into our own
`undergrass:pollen_sprite` model layer — it does not even call the vanilla
method at runtime; `setupAnim()` likewise copies 1.21.1
`AllayModel#setupAnim`'s **flying animation** (head tracking, wing beats, body
tilt, hovering bob, arm swing) with the same constants, while the allay-only
dance / spin / held-item states degrade to `false` / `0`. The render type
(`entityTranslucent`) is the allay's too. `pollen_sprite.png`,
`pollen_sprite_emissive.png` and `pollen_sprite_emissive_dim.png` are full copies
of the allay sheet under our own namespace. No `minecraft:` path is referenced.
The model class goes under
`common/.../pollen/client/` (`PollenSpriteModel` / `PollenSpriteRenderer` /
the emissive layer), while renderer registration is hooked from
`fabric/.../client/ExampleModFabricClient` and the NeoForge client entry —
the same split as the existing particle providers. Textures are shared; only
registration is per-loader.

## Build

```bash
./gradlew build
```

Artifacts land in `fabric/build/libs/` and `neoforge/build/libs/`.
To launch a development client: `./gradlew :fabric:runClient` and
`./gradlew :neoforge:runClient`.

[GitHub Actions](https://github.com/wjx-cookie/UnderGrass/actions) runs a lightweight build on push, on PR and via manual dispatch;
with dependencies cached it finishes in about a minute. **A green build only
proves the Java compiles and the jars package** — dimension JSON, loot tables,
blockstates, models and textures are loaded at runtime and are not verified by CI.
Terrain-settings errors in particular will only show up as a startup crash in
game, so a local `runClient` pass is still needed for the real feel.

### If `maven.neoforged.net` times out (mainland China)

`Could not resolve net.neoforged:neoforge:21.1.252` followed by `Connect to
maven.neoforged.net:443 ... Connection timed out` is a **network issue, not a
code issue** — the official NeoForged maven (CDN77) is often unreachable from
mainland China, and Gradle waits for the TCP timeout (a failed configure can
take 17 minutes). CI stays green because GitHub Actions resolves it from
outside.

Use the optional [`gradle/neoforged-mirror.init.gradle`](gradle/neoforged-mirror.init.gradle):

```bash
# one-off
./gradlew build -I gradle/neoforged-mirror.init.gradle
# or install once, for every Gradle project on this machine
cp gradle/neoforged-mirror.init.gradle ~/.gradle/init.gradle
```

It rewrites any `maven.neoforged.net` repository URL — including ones injected
by Loom / the NeoForge Gradle plugin — to the ForgeCDN mirror *before* Gradle
tries to connect. **Merely appending a mirror to `repositories { }` does not
work**: Gradle walks repositories in order and hangs on the official one first.
Two other options: a working proxy via `systemProp.https.proxyHost=...` /
`systemProp.https.proxyPort=...` in `gradle.properties`, or
`-Djava.net.preferIPv4Stack=true` when only the AAAA record times out.
This script is local-only, is not applied by CI, and does not change the default
build or add any dependency.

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

The grass → door conversion works in the **Overworld and `undergrass:undergrass`
alike**, with the same rules.

**One-way door (Doraemon-style).** The door can only be entered from one side; the
other side is blocked. A permanent near-zero-thickness (**1px**) back plane sits on
the opposite side of the door leaf (the `facing` side): from there it looks like a
wooden plank wall and you can never walk through. Opening the door from the leaf
side lets you step into the door cell, but the plane stops you from passing out
the far side. Its collision is added to `getShape` / `getCollisionShape` /
`getInteractionShape` without eating the door cell's interior space; the door leaf,
drops and open/close behaviour stay vanilla. Four **thin side faces / frame edges**
sit in that same 1px layer together with a centre face: the model is split into
five **non-overlapping** pieces, all strictly inside the 16³ block grid — nothing
sticks out of the block cell, and no two coplanar faces cover the same pixels, so
there is no z-fighting flicker. They are visual only and add no collision. The
blocked side currently uses the **vanilla oak plank side texture** as a
placeholder (`shrink_door_back` model, `minecraft:block/oak_planks`).

**Paired doors.** First opening a door now spawns and binds its counterpart in the
other dimension (Overworld ↔ `undergrass:undergrass`), one-to-one, persisted in
the world save. Breaking either door removes the other and drops the door item
**at the breaking player's feet**; with no player involved (explosion, command,
chunk unload) it scatters around the broken side. Opening a door never teleports
by itself — stepping into the open door cell does, so the player keeps the choice
of whether to go. Through the door you can see the other side **and interact with
it**: a server-side ray/plane test maps the cursor to a local UV in the window,
and **only** aiming at the small door inside opens / closes the bound door in the
other dimension (vanilla `DoorBlock.setOpen`, with a local feedback sound).
Everywhere else the click passes through to the near door's normal open/close.
General "reach through and toggle far-side blocks" forwarding was tried and
dropped; containers and entity interactions stay out of scope (they would need a
remote-level player proxy or a second client world). No client pipeline changes.

### Immersive view

The final design is a **single live layer + per-door last-captured snapshots for
portals inside portals**, behind a config switch. The client render hook is now
in place; it still needs a local `runClient` pass on each loader, since CI only
compiles Java.

- **Draw-time culling**: candidates come from the synced endpoint list, narrowed
  by an explicit **behind-the-player dot-product test** (look vector vs player→
  door), distance, the view funnel, one-way side and finally vanilla `Frustum`.
  The camera dirty marker (cell change / turning) decides whether to recompute;
  standing still reuses the cached visible set. The server-side ticket funnel
  deliberately does **not** follow head turning, so loading tickets do not
  flicker when the player looks around.
- **Offscreen picture texture**: each frame the server sends is uploaded once
  into a `DynamicTexture` and bound through `RenderType.textSeeThrough`. There is
  **no second world rendered into a `RenderTarget`** — that is the cost cut by
  "the far side only renders, never ticks".
- **Screen-aligned UV**: the quad's UVs are shifted by the camera's lateral
  offset and pitch so the picture parallaxes with the viewpoint instead of
  looking like a pasted still. This is a CPU-side derivation, not a custom GLSL
  shader; a true `gl_FragCoord` screen-space sample is a possible later upgrade.
- **Portal inside a portal**: a smaller inner quad in the middle of the window
  samples the **other door's stored history frame**, attenuated for layer 1.
  Each frame now carries the yaw/pitch it was captured at and is sampled with
  depth-dependent parallax, so the inner quad gets its own UV shift plus a
  "current camera − capture pose" correction — the viewpoint inside the small
  door is viewpoint-consistent, not a fixed pasted still. No recursion, no
  stencil, no layer cap. No history frame yet → the plank wall stays.
  **Honest limit**: this is a synthetic low-res frame of a frozen far side, not
  a real second-world render, so it is an approximation of the true viewpoint.
- The live layer is refreshed at a low rate only for doors with a player nearby,
  kept in memory and sent in the same payload (never written to the save); the
  history frame is what gets persisted and overwritten on each crossing.

- `config/undergrass-portal.properties` exposes only the useful switches:
  `immersive`, `view_culling`, `door_in_door_snapshots`, `load_radius`,
  `snapshot_refresh_ticks`, `half_tick` (default false), `teleport_enabled`.
  The master switch only downgrades the **visuals** (back to the plank wall +
  vanilla dimension change); bindings, break linkage, teleport and the
  dimension entrance always work. No config library is used. Internal constants
  (`halo`, snapshot dimensions, `funnel_hold_ticks` = 200, `VIEW_HOLD_MILLIS`,
  parallax/attenuation factors) stay in code — see [Configuration](#configuration).
- **Retention window**: the funnel set is not rebuilt from scratch — a hit just
  refreshes its expiry, and only chunks that have not been needed for
  `funnel_hold_ticks` leave the set. The client view set has a matching
  `VIEW_HOLD_MILLIS` hold, the frame upload is keyed by content hash + size
  (a fresh sync packet alone does **not** re-upload), and the client cache
  version only advances when endpoints or switches change — a live-frame
  refresh does not blow the view hold. Turning your head or shuffling near the
  door is a cache hit with near-zero cost; `Frustum.isVisible` still filters at
  draw time so a briefly stale set cannot draw a door behind you. Stale
  textures for unbound doors are pruned on every cache replacement. Turning
  `immersive` off drains the whole ticket batch immediately, so switching it
  back on cannot reuse expired tickets.
- **Optional half-tick** (`half_tick=true`): the far-side ticket radius goes from
  0 (full chunk, level 33) to 1 (block-ticking, level 32), so block entities and
  scheduled block ticks run there while entities still do not tick. Changing the
  option drains the whole ticket batch with the old radius before re-adding.
- **Only load, never tick**: the other side gets a radius-0 region ticket per
  required chunk (full-chunk level 33), so it is loaded and lit but its entities
  and block entities do not tick — mobs freeze, grass does not grow, the sky does
  not advance. Tickets are diffed every 5 ticks against the view funnel.
- **View culling**: a narrow funnel from the player's eye through the 2×1 door
  decides which chunks are ticketed and which would be drawn; `load_radius`,
  `halo` and the spread are all in **chunks** (the funnel folds block
  coordinates before stepping), and the halo covers edge gaps when looking at
  an angle. Camera movement, turning and funnel changes are the dirty markers.
- **Per-door last-captured picture**: each of the two doors stores one small
  RGBA frame of the opposite side, captured on first bind and overwritten when
  the player walks through it (the last view when leaving). It travels in a
  single sync payload with the bindings and switch values, and is cached on the
  client by door key. A portal seen through the portal shows this stored frame
  instead of opening a second render layer — no recursion, no stencil, no layer
  cap. No history yet falls back to the plank wall.
- Reconciliation every 5 ticks finds vanished doors (player break, explosion,
  command, chunk unload), so no per-break-path injection is needed.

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

- `undergrass:pollen` is a nest block. The heavy-core model is **copied in
  full** into `models/block/pollen.json` — the 8×8×8 element and display
  transforms — with no `parent` pointing at any vanilla model. Its texture is
  the finalized **8×8** pale-yellow three-shade noise pattern, used as-is on
  every face: the model's `texture_size` is `[8,8]` and all six UVs are
  `[0,0,8,8]`. The original heavy core needed a 16×16 sheet only because its
  side, top and bottom were three different 8×8 textures; we need just one.
- The block has gravity on its own, cannot be broken, and placing a block onto
  it replaces it directly.
- A glass bottle right-clicks the pollen block to collect it into a
  `undergrass:pollen_bottle`, which can pour the pollen back out, like mining and
  re-placing a beehive. Pouring returns a glass bottle.
- **Empty-hand left-click** makes the pollen disappear directly (no breaking,
  no drop) and lets occupants out. Unlike a beehive's single `facing` side,
  **every direction is tried** and any side with a collision shape is skipped,
  so sprites are not spawned inside walls.
- Nest occupancy strictly follows the vanilla `BeehiveBlockEntity` `Bees` list
  (`entity_data` / `ticks_in_hive` / `min_ticks_in_hive`) and travels with the
  bottle's `BLOCK_ENTITY_DATA`, so occupants already inside are taken along
  while ones outside are left alone. The pollen sprite entity is now
  implemented and consumes that release path — see
  [Pollen sprite — behaviour design](#pollen-sprite--behaviour-design).
- `undergrass:pollen_dust` is a dust particle with an **8×8 sprite holding a
  single honey-yellow mote** — an irregular grain with a bright core and a
  deeper yellow rim, not a solid square. Vanilla particle textures are 8×8 too.
  Multiple motes come from spawning multiple particle instances, never from
  drawing several into one texture. It is **not an ambient drift**: it puffs up
  on the pollen block in exactly four cases, and each case has its own particle
  type and motion profile (all four share the one sprite):
  - **removed** (empty-hand left-click): 16, widest burst, longest drift, lightest gravity
  - **bottled**: 10, tight upward pull, almost no sideways drift, short-lived
  - **poured back out**: 10, starts high and settles downward (negative lift), heavier gravity
  - **landed on / jumped on**: 8 on landing, 2 on an occasional step; a low flat
    puff with the strongest sideways drift that fades fastest

  All four use a short lift, low-frequency damped sideways drift, a very slow
  fall and a shrink-out, but with per-case speed, gravity, lifetime and drift.
- The pollen bottle is listed in the Building Blocks creative tab; the pollen
  block has no item form.

### Static true lighting (virtual light table)

A **static, zero-dependency true lighting** layer for 1.21.1 on both loaders.
It does not touch nibbles, does not write light packets and does not ship a
dynamic-light library — the vanilla block light engine does all the work.

- **Table by cell, not by entity.** `levelKey → packed cell → level 0~15`,
  kept in memory only. Ten sprites on one cell are a single record taking
  `max` (light does not stack anyway). Neighbouring cells are aggregated with
  hysteresis: merge at radius 2 with 4 occupants, split only past radius 4, and
  only a change of the representative cell counts as an update.
- **One injection point.** `BlockLightEngine#getEmission(long, BlockState)`
  returns `max(vanilla, table)`; propagation, `DataLayer` writes and
  `light_update` packets are left entirely to vanilla. A second mixin marks
  cells dirty when a chunk's light sources are propagated.
- **One front door.** Source ticks reconcile on the server thread, a 4-tick
  batch window commits the diff, and each dirty cell goes through
  `level.getLightEngine().checkBlock(pos)` — never through the underlying
  engine directly (that corrupts its unsynchronised node set).
- **Lifecycle**: disappearing sources (removal, dimension change, chunk
  unload, logout) are reconciled away; chunk load replays the table; restarts
  rebuild from ticks with zero save residue.
- **Bonus: a moving light for held glowing items.** A player only becomes a
  light source while holding a light-emitting item (main hand or offhand; the
  brighter one wins). **Different items give different levels**, matching the
  brightness of the block they place — lantern / glowstone / sea lantern / lava
  bucket etc. at 15, torch / end rod / glow berries at 14, soul torch / soul
  lantern at 10, redstone torch / glow lichen at 7, and so on, following the
  same per-item level tables used by existing dynamic-light mods and datapacks.
  Putting the item away removes the light; switching to another glowing item
  changes its level. Standing still costs nothing. This is also the first real
  consumer of the pipeline — check F3's **B** value to verify — and the future
  pollen sprite will use the same API.
- **Underwater extinction (for the tamed pollen sprite only).** Reusable
  condition helper: when a water-sensitive source's own cell contains water
  (including flowing water), its effective level becomes 0, so the source is
  deregistered instead of left in the table, and the scene actually darkens.
  Held glowing items do **not** use this condition. It does **not** kill the
  sprite: only tamed sprites are water-tolerant; untamed ones dissolve on
  contact with water (a separate death rule). The sprite reads it on throttled
  ticks, only writing to the table when the level or the cell actually changes.
  A separate, strictly visual "full-body self-glow" layer belongs to every
  sprite and is **not** part of this lighting pipeline — see the behaviour
  design below.

Level identity is captured from `LightChunkGetter#getLevel()` in the mixin, so
no private engine fields are referenced.

**Compatibility fallback (config-driven, no new dependencies).** Mod presence is
checked once at startup through Architectury's platform API; the result is a
three-state switch, reported once in the log:

- `ACTIVE` — nothing conflicting; we own the held-item moving light.
- `DELEGATED` — a moving-light library (e.g. [LambDynamicLights](https://modrinth.com/mod/lambdynamiclights)) is installed, so
  **only the player's held-item light is handed to it**: we stop registering
  held-item sources, but the virtual light table, both mixin injections and the
  single `checkBlock` front door all stay on. Only this one generic capability
  changes hands; no gameplay semantics move with it. No second light system
  runs for held items (we register none), and the pollen sprite keeps our own
  lighting API.
- `DISABLED` — an incompatible engine replacement / mod (Starlight, Phosphor,
  or anything in the configurable list) is present. Both mixin injections
  short-circuit, the table is not ticked or flushed, no periodic `checkBlock`
  runs, and already-registered sources are drained. On the first disabled tick
  the whole table is additionally revoked through the single `checkBlock` front
  door, so clients that already received a level-15 light packet get their
  update and no stale B value is left behind. Mixin injections use
  `defaultRequire: 0` so a replaced light engine can no longer crash startup;
  the runtime switch does the rest.

`config/undergrass-light.properties` (self-read, no config library) carries
`mode` (`auto` / `off` / `force`), the editable `incompatible_mods` and
`dynamic_light_mods` id lists, and the sub-options below — new mods can be
added without recompiling.

**Does handing things to a library change gameplay?** For **held items**, no:
glowing items still light the surroundings, and door / teleport / binding
behaviour is untouched. Only the *implementer* changes, so exact per-item
levels and refresh rate become the library's own (not necessarily
bit-for-bit identical to `LuminousItems`).

**Could the pollen sprite's light be handed over too?** That one **would**
change gameplay, which is why it is deliberately not done. The sprite's glow
is not a generic "put a light at the entity" feature — it carries the design's
semantics: fixed tiers (adult 15 / baby 7 / bottled 10), water extinction only
for tamed sprites (level → 0, revoke, visuals darken, sprite survives),
group aggregation with hysteresis (4 sources in R=2 merge into one
representative cell), distance-based tick thinning, revocation on the untamed
entity's death by water, and a separate all-body self-emissive render layer
that dims one step in water. A general dynamic-light library knows none of
these, so delegating would silently drop the underwater rule, the tiers and
the aggregation behaviour, or require an adapter layer that is more complex
than keeping the table. `DELEGATED` therefore keeps the virtual light table
exactly so the sprite's future behaviour stays identical on both loaders.

Light-thread/main-thread desync, chunk-edge seams and a one-frame stale client
mesh can be mitigated but not eliminated.

### The dimension `undergrass:undergrass`

- `dimension_type` matches the overworld (skylight, day/night, `min_y -64`,
  `height 384`, coordinate scale 1.0). No sky/lighting customisation yet.
- Terrain uses a **self-authored noise settings** file, `undergrass:micro`:
  generation height 256 (-64~192) with empty space above the terrain, no oceans
  (sea level at the bottom, aquifers and ore veins off), only small scattered
  ponds, a pure grass-block surface over dirt, gentle but not flat relief, and
  slightly more broken ground than the overworld. World generation is therefore
  not a copy of the overworld.
- **First biome: `undergrass:short_grass_meadow`** (Short Grass Meadow / 短草草甸),
  now the fixed biome source of the dimension instead of `minecraft:the_void`.
  Its climate, carvers, precipitation and mob spawners follow the vanilla Plains
  (`downfall=0.4`, `temperature=0.8`, `has_precipitation=true`, the three vanilla
  air carvers, and the full Plains spawner set for creature / monster / ambient /
  underground_water_creature). **No custom sky, fog, water or water-fog colours
  at all** — `effects` carries only the vanilla cave mood sound, so all colours
  come from the vanilla default (temperature-based) calculation. The only
  decorations are two grass patches under our own ids, based on vanilla
  placements: `undergrass:short_grass_patch` = `minecraft:patch_grass_plain`
  (`minecraft:patch_grass`, noise-threshold count 16/9, `WORLD_SURFACE_WG`) and
  `undergrass:tall_grass_patch` = `minecraft:patch_tall_grass`
  (`rarity_filter` chance 3, `MOTION_BLOCKING`). Both are dialled up from the
  vanilla Plains / Meadow values (10/5 and chance 5) so the grass is visibly
  lush, but stay below the savanna `count=20` blanket — still noise-varying,
  not a solid carpet. **No flowers** (`flower_plains` / `flower_meadow` are not
  listed), no trees, no ores, no other features. Our small grass-tree blocks / features
  and the later giant-grass biome are **not** in yet.
- To check it in game: `/execute in undergrass:undergrass run tp @s 0 120 0`,
  then confirm the dimension id in F3. Dimension types load only on server
  start — changing them needs a restart, `/reload` does not refresh them.
- Door textures are **vanilla oak placeholders**; the spore and pollen-dust
  particles use their own textures. The pollen block texture is finalized;
  artwork for the still-unimplemented content is drawn later.

## Configuration

Two self-read properties files, no config library:
`config/undergrass-light.properties` (lighting fallback) and
`config/undergrass-portal.properties` (immersive view). The in-game screen is
the friendly front end to the same two files; editing either by hand is
equivalent. Portal options reload on save, lighting detection runs at startup.

### Mods-menu config screen

Only **useful** options are exposed — feature switches, the delegation policy,
obvious performance tiers, and toggles that change gameplay. Internal
constants (funnel halo, snapshot dimensions, parallax/attenuation factors,
retention and reconcile intervals, drop scatter, attribution window) stay in
code instead of cluttering the screen with numbers nobody changes.

The screen is drawn with vanilla GUI widgets over the two self-read properties
files, paged 8 rows at a time, with per-page defaults, save, and prev/next.
Saving reloads the portal config immediately; lighting detection happens at
startup, so those entries are marked "needs restart" in the title.
[`ConfigOptions`](common/src/main/java/undergrass/config/ConfigOptions.java) is the single source of truth — adding a line there adds a row
to the screen.

- **NeoForge**: the built-in `IConfigScreenFactory` extension point is
  registered on the client dist, so UnderGrass gets a config button in the
  built-in mod list. Nothing external is needed.
- **Fabric**: [Mod Menu](https://modrinth.com/mod/modmenu) *auto-detects* the mod entry and `custom.modmenu`
  metadata, but **not** the config entries themselves — a gear icon needs a
  `modmenu` entrypoint implementing `ModMenuApi`. `fabric.mod.json` declares
  that entrypoint, and `com.terraformersmc:modmenu:11.0.5` is a
  **`modCompileOnly`** (compile-time / optional-at-runtime) dependency: Mod
  Menu supplies the real interfaces when installed, and the entrypoint is
  never read when it is absent. No runtime dependency is added and Mod Menu
  is not listed under `depends`.

Visible options (13): light — `mode`, `incompatible_mods`,
`dynamic_light_mods`, `held_item_light`, `water_extinction`; portal —
`immersive`, `view_culling`, `door_in_door_snapshots`, `load_radius`,
`snapshot_refresh_ticks`, `half_tick`, `teleport_enabled`.

## Status & roadmap

**The pollen line comes before everything else.** After it, the order is:
grass-tree blocks → hand-drawn textures → the short-grass biome → tree features →
structures. The short-grass biome itself is now registered (see "The dimension");
its tree features are still design only. The **pollen block, pollen bottle,
pollen dust, release path, static true lighting pipeline with its held-item
moving light, and the pollen sprite entity** are all implemented (see
"What works now"). The behaviour contract below is the design record for that
entity; the flower tree, grass tree and giant-grass biome remain design only.

### Pollen line (highest priority)

- **Flower "tree"**: a second tree-scale feature next to the grass tree. Its stem
  reuses the grass stem, so there is no separate flower-stem block. **Petals and
  filaments are deliberately left undefined for now.**
- **Pollen block**: the nest of the pollen sprite, generated together with the
  flower tree and sitting on top of the filament. The heavy-core model is
  **copied in full** rather than referenced; no hardness, piston behaviour,
  sounds or rarity are inherited, but it does have gravity. It cannot be broken;
  placing a block onto it replaces it directly.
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
  inside; ones still outside stay where they are. The full behaviour contract
  (taming, reputation, splitting, water rules, light/glow layers) is recorded
  under [Pollen sprite — behaviour design](#pollen-sprite--behaviour-design-design-only).

### Pollen sprite — behaviour design

Design contract: the entity is intended to move to the allay's brain/Activity
system; **this first implementation uses the Goal system instead** so the whole
behaviour loop can be verified in game. The model and textures are made
separately (copied from the allay for now); this section is the AI contract. It plugs into the existing lighting API (`register` /
`remove`, `levelKeyOf`, `shouldTickSource`, `waterSensitiveLevel`) and keeps the
table's "by cell, not by entity" rule, the single `checkBlock` front door and
zero work while idle. Day/night reads the dimension's own time
(`undergrass:undergrass` has skylight).

**Untamed behaviour**

- At night it stays within a fixed, configurable radius **centred on its own
  nest**. A passing player makes it circle that player — a moving torch.
- It **avoids** a player holding a water bucket, or one whose **reputation is
  too low**. Reputation is a per-player counter persisted with the player save:
  breaking a nest or hurting a sprite lowers it, it recovers slowly, and the
  threshold / amounts / recovery rate are configurable. Low-reputation
  avoidance reaches further than bucket avoidance.
- Behaviour priority: **avoid > move into a nest > dissipate > circle**.
  "Dissipate" and "dissolve on water" are **death styles**, not behaviour tiers.
- During the day, sprites with a nest return to it; homeless ones dissipate at
  sunrise. Both dissipation and nest re-formation use the existing
  `PollenDustFx.Mode.BREAK` dust.
- **Untamed sprites dissolve on contact with water** (rain/snow, water poured
  from a bucket, water bodies). Rain counts, so an untamed sprite heads back to
  its nest to shelter; sprites inside the `Bees` data layer are safe. A player
  who drowns a sprite is treated as "hurting a sprite" for reputation.
- A nest holds **at most 3** sprites. If the nest is broken by anything other
  than bottling, the sprites gather at the old position with dust and form a
  **new empty nest in the same spot**, same orientation. Bottling takes every
  sprite along, so no sprite is left to re-form anything, and moving a nest this
  way is **not** reputation damage.
- A homeless sprite first moves into a nearby nest that is not full. When a nest
  is not full, one random sprite inside it (or nearby, if empty) **splits into
  two juveniles**: 1→2, the juvenile takes a slot, night-only, low-frequency
  with a cooldown; one of the two returns to its original nest and the other
  moves in. Juveniles do not split, glow at 7 instead of 15, and after a
  configurable growth time regain everything (15, splitting, full behaviour).
  The 3-slot cap naturally stops the loop.

**Taming & bottling**

- Two paths coexist: a **tamed** sprite can be bottled directly with a glass
  bottle into `undergrass:pollen_sprite_bottle` (Bottled Pollen Sprite / 瓶装花粉精灵),
  a new glowing item at level 10 entered as a **non-block item exception**
  in the held-light table (per-Item cache, no pipeline change). An **untamed**
  one can only be taken **together with its nest** — the existing
  `pollen_bottle`, whose `Bees` occupancy travels in `BLOCK_ENTITY_DATA`.
- Taming is by **feeding pollen / seeds by hand** (attempt count, failure rate
  and exact item are left for implementation). The tamed flag lives in entity
  NBT and survives homing, bottling, dimension changes and restarts; juveniles
  never inherit it.
- **Tamed sprites do not home**, never enter the `Bees` occupancy layer (so
  bottling one cannot leave a ghost slot), use a **separate complete behaviour
  set** rather than the untamed AI, and take part in neither "move into a nest"
  nor "be chosen for splitting". Their daytime behaviour, avoidance rules and
  the rest of that separate AI are deliberately **left open**.

**Light & glow, two independent layers**

- Environment light from the virtual table: adult **15**, juvenile **7**,
  bottled sprite item **10**. The tamed-only underwater extinction above sets
  the effective level to 0, deregisters through `checkBlock`, and darkens the
  scene — it never kills the sprite.
- **Full-body self-glow** (an enderman-eyes-style emissive material layer that
  looks bright but does **not** light the environment) belongs to **every**
  sprite: adult, juvenile, tamed, untamed. It is purely a renderer concern,
  decoupled from the light table. **Entering water drops this glow by one
  step** — a visual step down, not a level-0 table write. Exact glow steps,
  whether the narrow fluid check or the wider water rule drives it, and the
  dissolve-instant behaviour are left for implementation.

### Grass tree

"**The tree is grass, the grass is the tree**": following vanilla tree
conventions, the sapling is a grass sprout, stems are logs, leaves are leaves,
with a stripped grass stem and grass seeds growing on seeding grass. Natural
small grass trees only for now; 2×2 four-sprout growing and large grass trees
(with lignified stem / grass core) are shelved.

Deliberately **not** in this version: the giant-grass biome, small grass-tree
blocks / features, crafting recipes, petal and
filament shapes, and mob code (designs are being revealed one at a time — the
pollen sprite is the first, and its entity / AI contract is now in code — see
the section above). The dimension entrance
itself (paired doors, teleport) and the single-layer see-through view are now
implemented; a true second-dimension `RenderTarget` pass and custom GLSL are not.

---

## 中文说明

[↑ 返回目录](#contents)

本项目是 **草方块里的微观世界**（玩家缩小进入一块草方块内部），不是地下/洞穴世界，尚未发布。

采用 Architectury 多加载器结构：`common/` 放共用逻辑，`fabric/` 与 `neoforge/` 各放入口与平台适配；模组 ID 与 Java 包名均为 `undergrass`。

#### 文件位置

- **编译期依赖**（仅 Fabric 的 [Mod Menu](https://modrinth.com/mod/modmenu) API，运行时可选）三处：[`fabric/build.gradle`](fabric/build.gradle) 的 `dependencies { }` 里 `modCompileOnly "com.terraformersmc:modmenu:$rootProject.modmenu_version"`、同文件 `repositories { }` 里的 [Terraformers maven](https://maven.terraformersmc.com/releases/)、根 [`gradle.properties`](gradle.properties) 的 `modmenu_version = 11.0.5`；配套声明在 [`fabric/src/main/resources/fabric.mod.json`](fabric/src/main/resources/fabric.mod.json) 的 `entrypoints.modmenu` 与 `custom.modmenu`。不进 `depends`、不新增运行时依赖；NeoForge 侧一行依赖都不用。
- **双端共用资源一律放** [`common/src/main/resources/assets/undergrass/`](common/src/main/resources/assets/undergrass/)：`models/block/`、`models/item/`（模型 json），`textures/block/`、`textures/item/`、`textures/particle/`（贴图），`blockstates/`、`particles/`、`lang/`；数据包文件放 [`common/src/main/resources/data/undergrass/`](common/src/main/resources/data/undergrass/) 与 [`data/minecraft/tags/`](common/src/main/resources/data/minecraft/tags/)。
- **花粉精灵**（未实现）贴图新建 `textures/entity/`，如 `pollen_sprite.png`、自发光层 `pollen_sprite_emissive.png`；瓶装物品用 `textures/item/pollen_sprite_bottle.png` + `models/item/pollen_sprite_bottle.json`。**实体模型不是 `models/block` 那种 json**，1.21.1 用 Java 的 `ModelPart` 搭层级（或实体模型加载器），模型／渲染器类放 `common/.../pollen/client/`；**几何与动画都不是手写**：`PollenSpriteModel.createBodyLayer()` 里逐字复制了 1.21.1 `AllayModel#createBodyLayer`（七个部件、UV、`CubeDeformation`、`PartPose` 全原值）烘到自家 `undergrass:pollen_sprite` 模型层，**运行时连原版方法都不调**；`setupAnim()` 逐字复制 1.21.1 `AllayModel#setupAnim` 的**飞行动画**（头随视线、翅膀摆动、身体前倾、悬浮起伏、手臂摆动）与原值常量，悦灵特有的跳舞／旋转／持物状态退化为 `false`／`0`；渲染类型也照原版 `entityTranslucent`。三张贴图整份复制进 `textures/entity/`，不引用任何 `minecraft:` 路径。渲染器注册分别挂 Fabric 客户端入口与 NeoForge 客户端入口——贴图共用、只有注册分端，和现有粒子提供者分工一致。

#### 缩小之门与传送

**当前可用**：骨粉右键原版两格高草 3 次变成「缩小之门」（粒子 8/24/64、每 5 分钟 -1、归 0 变回高草）；**主世界与 `undergrass:undergrass` 同一套转换机制**；门按原版门惯例只有下半格掉落自身，无合成配方。**单侧通行（任意门式）**：门只从一边进，另一边堵着——门板对侧（`facing` 所指一侧）恒有一块**近乎零厚度（1px）的背板平面**，从那侧看是木板墙、永远走不进来；从门板侧开门能走进门格，但被背板挡住穿不到另一边。背板碰撞加在 `getShape`/`getCollisionShape`/`getInteractionShape` 上，但**不挤占门格内部空间**；**4 条薄侧面门框**与中心面同处这 1px 层内，模型拆成 5 块**互不重叠**的几何、严格落在 16³ 方块格内——**不突出方块格之外**，也没有共面覆盖导致的 z-fighting 闪烁；只做视觉、不进碰撞。门板与开关、掉落行为保持原版。**堵着的一侧暂用原版橡木木板侧面纹理占位**（`shrink_door_back` 模型）。**两两绑定与传送已做**：首次开门才在另一维度（主世界 ↔ `undergrass:undergrass`）生成对应门并一对一绑定，随世界存档持久化；破坏任一门，另一门一并移除、门物品**掉在破坏者脚边**（爆炸／命令／区块卸载等无玩家破坏则散在被破坏方周围）。开门本身不传送，**玩家自己走进打开的门格才传**，保留「要不要过去」的选择权。每 5 tick 对账发现消失的门，不为每种破坏路径单写注入点。门内看见另一边与**透过门交互都已做**：服务端用「眼位 + 视线向量 × 背板平面」求交算出准星在画面里的局部 UV，**只**在对准画面里那扇小门时转发到另一维度的绑定门、开／关它（原版 `DoorBlock.setOpen`，本侧补音效）；画面其余区域一律放行，本门照常开关。「隔门摆弄对面方块」的通用转发试过并撤掉了，容器菜单与实体交互也不做（需要远端 Level 的玩家代理或第二客户端世界）。纯服务端射线判定，不写自定义包、不碰渲染管线。

#### 沉浸式观感

**沉浸式观感**（最终档＝单层实时窗口 + 每门一张「上次拍的图」处理门中门，整体挂配置开关）：服务端与数据层、客户端渲染钩子都已接上，仍需本地 `runClient` 实测观感（CI 只编译 Java）。**绘制时视线剔除**：候选门来自同步缓存的端点表，先做**玩家背后剔除**（视线单位向量点乘「玩家→门中心」，≤0 说明在身后，与 `Entity.getLookAngle` 同一约定），再按距离、视线漏斗、单侧通行、原版 `Frustum` 收窄；相机脏标记（跨格／转头）才重算，静止复用缓存。服务端强加载票的漏斗**故意不跟着转头**，否则票会随视角抖动。**离屏画面纹理**：每帧画面上传一次 `DynamicTexture`、用 `RenderType.textSeeThrough` 采样，**不自建 RenderTarget 把第二个世界再渲一遍**——这正是「对面只渲染不走时刻表」省掉的最大一块。**屏幕坐标对齐 UV**：quad 的 UV 按相机横移与俯仰平移，照片跟着视角对上有视差，不是墙上贴死图；这是 CPU 侧推导、不是自定义 GLSL，真正的 `gl_FragCoord` 屏幕采样留作后续升级。**门中门贴图接上**：窗口中央一个更小的子 quad 采样对门自己的历史帧、按第二层衰减，不递归、不要 stencil／层数上限；没有历史帧就保留木板墙。每帧画面现在带**拍摄时的 yaw/pitch**，采样也有深度视差，小门里的视角按「当前相机 − 拍摄位姿」再校正一次 UV——**之前是固定 UV 死图，视角不对，这轮改对了近似**。诚实边界：它仍是一张合成的低分辨率冻结帧，不是真的把第二个世界渲一遍，所以是近似正确而非物理精确。实时层帧只对附近有玩家的门低频刷新、只在内存里随同步包发、不写存档；历史帧才持久化并在每次穿越时覆盖。`config/undergrass-portal.properties` 自读、不引配置库，主开关只降视觉（关掉退回木板墙 + 原版维度切换），绑定／破坏联动／传送／维度入口一律不关。对面**只加载不走时刻表**：按漏斗逐区块打半径 0 的强加载票（full-chunk 33 级；漏斗先把方块坐标折成区块再走，`load_radius`／`halo`／横向张开一律以**区块**为单位），光照齐全但实体与方块实体不 tick；票按漏斗**差量增删 + 滞留**：`funnel_hold_ticks`（默认 200）内命中只续期、不增删，只有长时间没再被需要的区块才退出；客户端视图集有对应的 `VIEW_HOLD_MILLIS` 滞留；帧上传按**内容哈希 + 尺寸**判定（同步包再来一次本身不重传），客户端缓存版本只在端点／开关变化时才升，实时帧刷新不会冲掉视图滞留——转头／小幅走动都是命中缓存、几乎零开销，绘制时 `Frustum.isVisible` 仍兜底所以短暂复用旧集合不会画出身后的门。整包替换时会顺手清掉已解绑门的纹理；关掉 `immersive` 会立刻整批撤票，再打开不会复用已过期的票。**可选的半走时**（`half_tick=true`）：对面票半径从 0（33 级）升到 1（32 级，block-ticking），方块实体与计划刻能跑、实体仍不 tick；切换该选项会先按旧半径整批撤干净再按新半径加。这是独立的性能／玩法选项，不再挂任何交互兜底的名义。每扇门各存一张小 RGBA 帧，首次绑定与每次穿越时覆盖（＝上次离开时看到的画面），随同一个同步包下发、客户端按门 key 缓存。

#### 花粉方块、瓶与尘埃粒子

**花粉线第一批**：花粉方块（沉重核心模型整份复制进自己的 json、不引用原版；**8×8 鹅黄三色噪点贴图就是定稿、原样使用**，模型 `texture_size` 与六面 UV 均改为对应 8×8 —— 原版之所以是 16×16，只因侧/顶/底是三张不同的 8×8 贴图，我们只需一张；有重力、不可破坏、放方块直接替换）、花粉瓶（玻璃瓶装、可再倒出、类似挖/放蜂巢）、**空手左键花粉直接消失并放出巢内精灵**（六面都试、跳过有碰撞的朝向防卡墙）、**花粉尘埃粒子**（8×8 贴图只画一颗**蜜黄不规则团粒**：亮核 + 略深黄外缘，不是实心方块；原版粒子贴图也是 8×8。多颗靠生成多个实例；**四个场合各有自己的粒子类型与运动参数、共用同一张贴图**：破坏消失 16 粒最散最久、装走 10 粒向上收拢几乎不横漂、倒出放下 10 粒从高处向下沉降、落上 8 粒／走动跳跃偶发 2 粒贴地横扑散得最快；均为短促上扬 → 低频阻尼横漂 → 极缓回落 → 末段收缩；**不做常驻飘尘**，只在花粉方块上这四种场合扬起）。巢内占用数据按原版蜂巢 Bees 口径随瓶搬运：已在巢内的带走、外面的不走；花粉精灵实体已落地，放出通道由实体接上。

#### 静态真光照与兼容回退

**静态真光照**（零依赖、双端一份 mixin）：**表按格子不按实体**（按 Level 分表、打包格子 → 等级 0~15，同格多只取 max），只注入 `BlockLightEngine` 读发射值那一步返回 `max(原值, 表值)`，传播、写 DataLayer、发同步包全交给原版；**不碰 nibble、不写同步包**。变更只在跨格时产生，聚合带迟滞（半径 2 内满 4 只才合、散到 4 才拆、代表格变化才算一次变更），4 tick 批处理窗口统一走 `level.getLightEngine().checkBlock` 这唯一正门。生命周期靠每 tick 活跃集合对账、区块加载按表重放、重启由 tick 重建，存档零残留。**附赠「手持发光物品」移动光源**：只有玩家手上（主手或副手，取最亮）拿着发光物品时才成为光源，**不同物品等级不同**——按放置成方块时的原版亮度，灯笼/萤石/海晶灯/熔岩桶等 15、火把/末地烛/发光浆果 14、灵魂火把/灵魂灯笼 10、红石火把/发光地衣 7 等，口径与现有动态光模组/数据包一致；收起物品即撤光，换物品即换等级，静止零开销。它也是这条链路的第一个验证者（看 F3 的 B 值）；花粉精灵实体落地后接同一套 API。另**「水下熄灭」只给已驯服的花粉精灵用**：可复用的条件判定按主流动态光口径，看光源自己那一格的流体是不是水（含流动水），是则有效等级归 0、走撤销而不是留一条 0 级记录、**画面跟着暗下来**；精灵按降频 tick 计算，只在等级或格子变化时才动表。玩家手持光源不启用此条件。**它不杀精灵**：已驯服的不怕水，未驯服的碰水即化是另一条独立的死亡规则。全体精灵另有一层纯渲染的「全身自发光」，不属于这条光照链路（见下方行为设计）。**性能**：聚合的连通聚类用空间哈希桶（只查 27 个邻桶）替代逐对比较；区块重放走按区块索引、不扫全表；源版本按 Level 分开，没变化的维度不跑聚合；无虚拟光的维度区块加载直接跳过；发光物品等级按 Item 缓存；原版发射值已满 15 时跳过查表。观测仍看服务端 tick 时间与区块段重建次数。**兼容回退（零运行时新增依赖）**：启动时用 Architectury 平台 API 检测一次模组列表，结果三态并在日志打一行——`ACTIVE`（自己管手持发光物品光源）／`DELEGATED`（检测到 `lambdynlights` 之类移动光源库 → **只把「玩家手持光源」那一段交给它**：我们不再登记手持光源，但虚拟光表、两处 mixin、唯一正门全部保留，花粉精灵仍走自己的光照链路；交出去的只是「物品手持」这一件通用能力，不搬玩法语义）／`DISABLED`（检测到 Starlight/Phosphor 类引擎替换或名单内不兼容模组：两处 mixin 注入短路、表不 tick 不 flush、不做周期性 checkBlock、已登记光源全撤销）。关链路的第一个 tick 还会把整张表通过唯一正门 `checkBlock` 一次性撤销发掉，客户端不会残留已收到的 15 级光包 / B 值。mixin 注入改 `defaultRequire: 0`，引擎被替换不再启动崩溃；`config/undergrass-light.properties` 自读、不引配置库，可配 `mode`（auto/off/force）、`incompatible_mods`／`dynamic_light_mods` 两个可编辑名单及少量开关，加新模组不用重新编译。**交给库会不会有玩法差异？** 手持光源那一段不会：玩家视角照样照亮周围，门／传送／绑定一律不动，只是每个物品的等级与刷新频率由库的口径定，不一定和 `LuminousItems` 逐位一致。**但精灵的光如果也交出去，会**——它不是「实体所在格放个光」这种通用能力，而是绑着固定三档（成体 15／幼年 7／瓶装 10）、只已驯服的水下熄灭（归 0 撤表、视觉变暗、不杀精灵）、结群聚合迟滞（R=2 内满 4 只合成代表格）、远处降频、未驯服遇水即化时的撤表，以及另一层「全身自发光入水降一档」的纯渲染层。通用动态光库不懂这些，交出去就等于悄悄丢掉水下规则、档位与聚合行为，或者要写一层比保留光表更复杂的适配层。所以 `DELEGATED` 特意保留虚拟光表，让精灵将来的行为在两个加载器上完全一致。编译绿不代表 mixin 生效，仍需本地 `runClient` 实测。

#### 模组菜单配置屏幕

**模组菜单里的配置屏幕**：只暴露**有用的设置项**＝功能开关、可接管策略、明显的性能档、会改变玩法的开关；内部常量（漏斗余量、快照尺寸、视差／衰减系数、滞留与对账周期、掉落散布、归属窗口等）留在代码里，不在屏幕上堆一排没人动的数字。屏幕用原版 GUI 组件自绘，直接读写两个 properties 文件，每页 8 行、可翻页、可恢复本页默认、可保存；保存后门配置立刻 reload，光照检测在启动期做，标题里标注「光照项需重启生效」。[`ConfigOptions`](common/src/main/java/undergrass/config/ConfigOptions.java) 是唯一清单，加一行屏幕就多一行。
- **NeoForge**：用内置的 `IConfigScreenFactory` 扩展点，在客户端 dist 注册，模组列表里直接出现配置按钮，不需要任何外部库。
- **Fabric**：[Mod Menu](https://modrinth.com/mod/modmenu) **自动探测的是 mod 条目与 `custom.modmenu` 元数据，不是配置项**；要齿轮按钮得有 `modmenu` entrypoint 实现 `ModMenuApi`。`fabric.mod.json` 声明该 entrypoint，`com.terraformersmc:modmenu:11.0.5` 是 **`modCompileOnly`（编译期／运行时可选）**，装了 Mod Menu 就由它提供真正的接口、没装时该入口根本不读；不新增运行时依赖，也不列进 `depends`。

屏幕里共 13 项：光照 `mode`／`incompatible_mods`／`dynamic_light_mods`／`held_item_light`／`water_extinction`；门 `immersive`／`view_culling`／`door_in_door_snapshots`／`load_radius`／`snapshot_refresh_ticks`／`half_tick`／`teleport_enabled`，全部真接线、加载时夹紧。

#### 维度与群系

**维度** `undergrass:undergrass`：维度类型照主世界，地形设置自写（无海洋只有池塘、纯草地表、起伏不过于平也不壮观、比主世界略碎）；**第一个群系「短草草甸」`undergrass:short_grass_meadow` 已做进去**，维度固定群系源从 `minecraft:the_void` 换成它，中英语言键齐。命名按原版构词（具体植被方块名 + 标准地貌词，对齐「向日葵平原」「樱花林」），不是诗意名。群系的气候、雕刻、降水、刷怪**跟原版平原差不多**：`downfall=0.4`／`temperature=0.8`／`has_precipitation=true`、三条原版 air carver、以及平原那整套 creature／monster／ambient／underground_water_creature 刷怪表；**天空不改色（用原版）**——effects 里只留原版洞穴氛围音，不写 `sky_color`／`fog_color`／`water_color`／`water_fog_color`，颜色全交给原版默认（按温度算）。植被只有两张自家 id 的草贴片、以原版放置配置为底：`undergrass:short_grass_patch`＝`minecraft:patch_grass_plain`（`minecraft:patch_grass`、noise-threshold count **16/9**、`WORLD_SURFACE_WG`），`undergrass:tall_grass_patch`＝`minecraft:patch_tall_grass`（`rarity_filter` chance **3**、`MOTION_BLOCKING`）。两者都从原版平原／草甸值（10/5、chance 5）**上调**，让**大量原版短草 + 原版两格高草**看得出来，但仍低于热带草原 `count=20` 的糊满式、保留噪声起伏，不是一整片草毯。**不要花**（不列 `flower_plains`／`flower_meadow`），也不生成树、矿石或其它地物。**我们的小型草（树）先不做**，巨型草群系也留到后面。可用 `/execute in` 测试。

#### 贴图现状

**贴图**：花粉方块那张就是定稿（没有另一张手画版）；孢子与尘埃粒子也是自定义，门为橡木门占位、堵着的一侧暂用原版橡木木板侧面纹理，未实现内容的贴图后期再画。

#### 花粉精灵行为设计（仅设计，未写码）

**花粉精灵行为设计**：以悦灵为基底（brain/Activity 体系，不是老式 GoalSelector），不抄采蜜授粉／蜂巢产蜜那套；模型与贴图由作者单独做，这里只记 AI 口径。接现成的光照 API（`register`/`remove`、`levelKeyOf`、`shouldTickSource`、`waterSensitiveLevel`），守住「按格不按实体」「只走 `checkBlock` 正门」「静止零开销」；夜出昼归读**草下维度自己的时间**（有 skylight）。

**未驯服**：夜里在**以自己巢坐标为中心**、半径可配置的固定范围活动；有玩家路过就主动在玩家周围盘旋（移动火把）。玩家**手持水桶**或**声誉过低**则躲避——声誉是随玩家存档持久化的玩家级计数，破坏巢／伤害精灵扣分、缓慢恢复，阈值／幅度／恢复速率全配置可调，低声誉躲避比水桶躲得更远。行为优先级 **躲避 > 入住 > 消散 > 盘旋**；「日出消散」和「遇水即化」是**死亡方式**，不插进行为表。白天有巢归巢、无巢日出消散；**未驯服的遇水即化（死亡）**：含雨雪、玩家倒的水、水体；雨天算但会**归巢躲雨**，白天在 Bees 数据层里的安全；玩家倒水弄死精灵算「伤害精灵」扣声誉。一巢**最多 3 只**；巢被破坏（装瓶除外）时精灵围原址、伴 BREAK 尘埃，在**原位同朝向**变出一个**空巢**；装瓶把精灵全带走、不算破坏扣声誉、自然不重放。无家可归的优先入住周围未满的巢；巢未满时里面（空巢则周围）随机一只**分裂成两个幼年**：1→2、幼年占位、仅夜间低频带冷却、一只回自己原来的巢一只入住；幼年 7 光不可分裂，成长时长配置可调，长大后全恢复。3 只上限自然收住循环。消散与重放空巢都用现有 `PollenDustFx.Mode.BREAK` 尘埃。

**驯服与瓶装**：两条路并存——**驯服的**才能用玻璃瓶直接装成新物品 `pollen_sprite_bottle`（瓶装花粉精灵 / Bottled Pollen Sprite，发光 10，作为**非方块物品例外**进手持光表、走按 Item 缓存）；**未驯服的**只能**连巢一起装**＝现有 `pollen_bottle`，Bees 占用随瓶搬运。驯服＝手持花粉／种子喂食（次数、失败率、具体物品等落地再定），状态存**实体 NBT**、归巢／装瓶倒出／跨维度／重启全保留，分裂幼年不继承。**驯服的不归巢**、不进 Bees 占用层（所以单装不会留幽灵占用）、**另立完整行为集**、不和未驯服一套 AI、都不参与「入住未满巢」与「被分裂选中」；白天做什么、躲避规则、独立 AI 细节都**后面单独定**。

**光与亮，两层独立**：环境光走虚拟表——成体 **15**、幼年 **7**、瓶装精灵物品 **10**；已驯服专属的水下熄灭把有效等级归 0、撤表、走 `checkBlock`、视觉也暗，**不杀精灵**。**全身自发光**（末影人眼睛式「看上去亮」、不照亮环境、纯材质渲染层）**全体精灵都要**：成体、幼年、已驯服、未驯服统一带；**入水后自发光降一档**，只是渲染档位下调，不写表、不走撤销。自发光档位表具体值、入水判定用窄流体口径还是宽口径、未驯服化掉那一瞬是否降档，落地再裁。

#### 下一步与构建

**下一步（仅设计，未写码）**：**花粉线优先于其他一切**——花粉精灵 AI 换轨到悦灵 brain/Activity 体系与正式模型贴图（暂时复制悦灵外观）、「花」（树，茎复用草茎；花粉随花树长在花丝上）。花瓣、花丝暂不定型；草树体系与大型草仍在后面/搁置。

**构建**：`./gradlew build`，GitHub Actions 在 push / PR / 手动触发时做轻量编译（约 1 分钟）。编译绿只代表 Java 能编，数据包、模型贴图与地形错误必须进游戏才能发现。

**国内网络：`maven.neoforged.net` 超时**：报 `Could not resolve net.neoforged:neoforge:21.1.252` + `Connect to maven.neoforged.net:443 ... Connection timed out` 是**网络问题不是代码问题**——官方 NeoForged maven（CDN77）在国内常被墙，Gradle 会一直等 TCP 超时（配置阶段能卡 17 分钟）；CI 绿是因为 GitHub Actions 在境外解析。用可选的 [`gradle/neoforged-mirror.init.gradle`](gradle/neoforged-mirror.init.gradle)：单次 `./gradlew build -I gradle/neoforged-mirror.init.gradle`，或 `cp` 到 `~/.gradle/init.gradle` 一次全局生效。它在 Gradle 发起连接**之前**把所有 `maven.neoforged.net` 仓库 URL（含 Loom / NeoForge 插件注入的）重写到 ForgeCDN 镜像；**只在 `repositories { }` 里追加镜像没用**——Gradle 按顺序试，官方那个先卡死。另两条路：`gradle.properties` 里配 `systemProp.https.proxyHost` / `systemProp.https.proxyPort` 走代理，或只有 IPv6 超时时加 `-Djava.net.preferIPv4Stack=true`。脚本纯本地、CI 不加载、默认构建与依赖不变。

## License

[**GPL-3.0-or-later**](https://www.gnu.org/licenses/gpl-3.0.html). See [LICENSE](LICENSE).

Copyright (c) 2026 wjx-cookie

The license covers the source code. Artwork, sounds and other assets, once added,
will be licensed separately.

## Links

- Source: https://github.com/wjx-cookie/UnderGrass
- Issues: https://github.com/wjx-cookie/UnderGrass/issues
- [Releases](https://github.com/wjx-cookie/UnderGrass/releases)
- [CI / Actions](https://github.com/wjx-cookie/UnderGrass/actions)
- [CHANGELOG.md](CHANGELOG.md)
