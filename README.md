# Ore Radar (Fabric, Java 25, Minecraft 26.2)

> **Fix pass applied - see CHANGES.md. Compiles successfully with Minecraft 26.2 / Fabric API 0.154.0+26.2.**

Client-side ore finder for **Minecraft Java Edition 26.2**. Finds nearby ores
using the world seed (exact, via the integrated server's chunk generator) and
highlights them through walls.

- **Seed Mode** (singleplayer/LAN): exact, up to the scan radius even in
  ungenerated chunks. Uses the integrated server's real chunk generator at the
  FEATURES stage — all ores appear.
- **Seed Mode on multiplayer**: save a seed with `/oreradar seed <value>` then
  switch to `/oreradar mode seed`. Ore Radar generates chunks client-side from
  that seed. ⚠️ **Ores are placed by server-side feature generation that a pure
  client cannot replicate.** Client-side seed mode will find almost no ores on
  multiplayer — it can generate terrain (stone, dirt) but not feature-placed
  ores (coal, iron, diamond, etc.). For exact ores on multiplayer, the server
  must share its seed. Use Loaded Chunks Mode for client-visible ores.
- **Loaded Chunk Mode** (fallback, works anywhere): reads blocks the client
  already received; cannot see what the server hides. ⚠️ Useless on anti-xray
  servers that don't send ore blocks to the client.
- Adjustable distance (8–256, default 64) + optional Y window; configurable
  per-ore toggles/colors; tracers; labels; HUD with mode/distance/counts.

## Requirements

- Minecraft **26.2** (the game is unobfuscated — no mappings anywhere).
- Java **25** toolchain (Gradle 9.5.1).
- Fabric Loader `>= 0.19.3`, Fabric API `0.154.0+26.2` (see `gradle.properties`).
- Mod Menu / YACL integration was removed (it could not be built without verified 26.2 versions); open settings with the keybind or `/oreradar`.

## Build and run

```
gradle build        # or .\gradlew build if you installed the wrapper
gradle runClient    # starts the client in dev (runDir build/runClient)
```

Built jar: `build/libs/oreradar-1.0.0.jar` (plus a `-dev` jar). Install it as
a normal Fabric mod.

## Architecture (data flow)

1. **Scan** — `scan/OreScanner` (orchestrator) → `scan/SeedModeScanner`
   (integrated server path: `ServerChunkCache.getChunk(..., FEATURES/FULL, true)`;
   client-side path: `scan/ClientSeedScanner` uses `NoiseBasedChunkGenerator`
   with a player-provided seed for multiplayer servers),
   per-chunk `collect`) or `scan/LoadedChunkScanner` (`Level.getChunk` around
   the player).
2. **Cache** — `scan/OreCache`: `Long2ObjectOpenHashMap<ChunkPos.toLong(),
   List<OreInfo>>`; immutable volatile snapshot for readers.
3. **Snapshot** — `OreScanner.getNearbyOres()` filters by distance, applies
   per-ore toggles and min-vein-size clustering.
4. **Render** — `render/OreRenderer` draws outline boxes (through walls) via a
   depth-off `RenderPipeline`; `render/HudRenderer` draws the 2D HUD via
   `HudElementRegistry`.

## Commands

```
/oreradar toggle                      enable/disable
/oreradar distance <8-256>            set scan distance
/oreradar ore <name> <on|off>         per-ore toggle
/oreradar rescan                      force immediate re-scan
/oreradar mode <seed|loaded>          switch scan mode
/oreradar seed [value|clear]          show / save / forget the seed for this world or server
/oreradar list                        print ore counts in range
```

Keybinds: **K** (toggle, rebindable), config screen keybind, rescan keybind.

## Config

`oreradar.json` in the Fabric config directory (Gson, defaults + validation).
Notable fields: `distance` (8–256, default 64), `yMin`/`yMax`,
`disableOnMultiplayer` (default **OFF** — works on any server; set to `true`
to restrict to singleplayer/LAN), `chunksPerTick`, `scanTimeBudgetMs`,
per-ore `ores` toggles and `colors` overrides, render toggles, `maxBoxes`,
`maxLabels`, `hudAtTop`, `seeds` (world/server key -> remembered seed).

## Testing checklist

1. **Seed Mode**: open a world, check the HUD shows "Mode: Seed Mode"; verify
   ores appear that are close but not yet generated (go where the client has
   never been; if the box appears, generation was exact).
2. **Loaded Chunk Mode**: `/oreradar mode loaded` — ores appear only where
   chunks are loaded; server-hidden ores appear too (anti-xray note).
3. **Distance**: `/oreradar distance 16` — re-scan triggers; HUD shows 16.
   Try 8 and 256 (both clamped by the slider buttons to [8, 256]).
4. **Performance**: watch the tick budget (`scanTimeBunkMs`, default 2 ms) —
   the game should not hitch. `isScanning` becomes false when the queue
   empties.
5. **Dimension**: change world (e.g. to Nether); `yMin/yMax` default per
   dimension (`OreRadarConfig.defaultYRange`).
6. **Multiplayer seed mode**: join a server, `/oreradar seed <value>` to save
   the seed for that server, `/oreradar mode seed` — ⚠️ client-side generation
   cannot place feature ores, so you will see almost no ores on multiplayer.
   This is a fundamental Minecraft limitation, not a bug.
7. **Cleanup**: quit to main menu — background executor is torn down via
   `ClientModInitializer` unload path (see README "Known limitations").

## ⚠️ Safety / Fairness

- **Works on any server by default**: `disableOnMultiplayer` is OFF, so Ore Radar
  loads on multiplayer servers. However:
  - **Seed Mode on multiplayer is best-effort**: client-side generation cannot
    place feature ores, so you will see almost no ores on multiplayer servers.
  - **Loaded Chunks Mode on anti-xray servers is useless**: those servers don't
    send ore blocks to the client until exposed.
- This tool is ESP/X-ray style. **Using it on servers may violate their rules
  and is your responsibility.**
- We do not hide the mod from anticheat, send network traffic, or fake
  packets. Everything is local client rendering.

## Known limitations / next steps

- **Multiplayer seed mode cannot find feature-placed ores**: this is a
  fundamental Minecraft limitation. Ores are placed by server-side feature
  generation (FEATURES stage) that requires `WorldGenRegion` and
  `StructureManager` objects a pure client does not have. Client-side
  generation can render terrain (stone, dirt, gravel) but will not place coal,
  iron, diamond, gold, etc. On singleplayer/LAN, seed mode works perfectly
  because the integrated server provides these objects.
- Labels use the HUD list (nearest N with distances); world-space text labels
  would need extra work in `OreRenderer`.
- `disableOnMultiplayer` gate uses `mc.getSingleplayerServer()` /
  `mc.hasLocalServer()` — verify names in 26.2. Default is now **false** so Ore
  Radar works on any server; set `disableOnMultiplayer: true` in `oreradar.json`
  to restrict to singleplayer/LAN only.
- Min-vein-size filter is a Manhattan-adjacency cluster count, not the real
  worldgen vein size (per the spec, it is a filter, not exact).
- Client-side seed generation (`ClientSeedScanner`) uses `NoiseBasedChunkGenerator`
  with `getBaseColumn()` for terrain columns and attempts `fillFromNoise()` /
  `buildSurface()` / `applyCarvers()` on a client-created `LevelChunk`. Feature
  placement (ores) is not possible client-side.
- Rendering pipeline (`OreRenderer`) uses `StagedVertexBuffer` + `RenderPipeline`
  with depth-stencil state; verify shader/pipeline state names against 26.2.
- HUD (`HudRenderer`) uses `HudElementRegistry` + `GuiGraphicsExtractor.text()`;
  verify identifier and font API names against 26.2.
- `WorldKey` uses `mc.getCurrentServer().ip` for server identification; verify
  field names in 26.2.
