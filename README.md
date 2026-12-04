# Ore Radar (Fabric, Java 25, Minecraft 26.2)

> **Fix pass applied - see CHANGES.md. Not yet compiled; renderer/HUD GPU wiring still pending.**

Client-side ore finder for **Minecraft Java Edition 26.2**. Finds nearby ores
using the world seed (exact, via the integrated server's chunk generator) and
highlights them through walls.

- **Seed Mode** (singleplayer/LAN): exact, up to the scan radius even in
  ungenerated chunks.
- **Loaded Chunk Mode** (fallback, works anywhere): reads blocks the client
  already received; cannot see what the server hides.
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
   (background executor, `ServerChunkCache.getChunk(..., FEATURES/FULL, true)`,
   per-chunk `collect`) or `scan/LoadedChunkScanner` (`Level.getChunk` around
   the player).
2. **Cache** — `scan/OreCache`: `Long2ObjectOpenHashMap<ChunkPos.toLong(),
   List<OreInfo>>`; immutable volatile snapshot for readers.
3. **Snapshot** — `OreScanner.getNearbyOs()` filters by distance, applies
   per-ore toggles and min-vein-size clustering.
4. **Render** — `render/OreRenderer` draws outline boxes (through walls) via a
   depth-off `RenderPipeline`; `render/HudRenderer` draws the 2D HUD.

## Commands

```
/oreradar toggle                      enable/disable
/oreradar distance <8-256>            set scan distance
/oreradar ore <name> <on|off>         per-ore toggle
/oreradar rescan                      force immediate re-scan
/oreradar mode <seed|loaded>          switch scan mode
/oreradar list                        print ore counts in range
```

Keybinds: **K** (toggle, rebindable), config screen keybind, rescan keybind.

## Config

`oreradar.json` in the Fabric config directory (Gson, defaults + validation).
Notable fields: `distance` (8–256, default 64), `yMin`/`yMax`,
`disableOnMultiplayer` (default **ON**), `chunksPerTick`, `scanTimeBudgetMs`,
per-ore `ores` toggles and `colors` overrides, render toggles, `maxBoxes`,
`maxLabels`, `hudAtTop`.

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
6. **Cleanup**: quit to main menu — background executor is torn down via
   `ClientModInitializer` unload path (see README "Known limitations").

## ⚠️ Safety / Fairness

- **Disable on multiplayer servers is ON by default**: on a real server, Seed
  Mode and highlighting are off unless you change the setting or turn it off.
  This tool is ESP/X-ray style. **Using it on servers may violate their rules
  and is your responsibility.**
- We do not hide the mod from anticheat, send network traffic, or fake
  packets. Everything is local client rendering.

## Known limitations / next steps

- Labels use the HUD list (nearest N with distances); world-space text labels
  would need extra work in `OreRenderer`.
- `disableOnMultiplayer` gate uses `mc.getSingleplayerServer()` /
  `mc.hasLocalServer()` — verify names in 26.2.
- Min-vein-size filter is a Manhattan-adjacency cluster count, not the real
  worldgen vein size (per the spec, it is a filter, not exact).

## Assumptions & verification list (26.2 API)

This project targets **unobfuscated Minecraft 26.2**, so official Mojang names
are used directly — no Yarn/intermediary mappings, no `mappings` line.
Since I could not compile against 26.2 in this environment, every uncertain
call is marked `// VERIFY` in the sources. Please verify:

1. `net.minecraft.server.integrated.IntegratedServer` package name;
   `server.getLevel(ResourceKey<DimensionType>)` returning `ServerLevel`.
2. `ServerLevel.getChunkSource()` (or the 26.2 equivalent).
3. `ServerChunkCache.getChunk(int, int, ChunkStatus, boolean)` signature —
   `ChunkStatus.FEATURES` exists; check for a `FULL` fallback path.
4. `LevelChunk.getBlockState(BlockPos)` in 26.2 (alternatives: `chunk.getBlock`,
   `chunk.getBlockStates()`).
5. `ChunkPos.getMinX/getMinZ/getMaxX/getMaxZ` and `toLong()`.
6. `Level.getMinBuildHeight()` / `getMaxBuildHeight()`, `Level.dimension()`.
7. `ClientLevel.getChunk(int, int)` (force-generate on multiplayer).
8. `BlockTags.{COAL,IRON,COPPER,GOLD,REDSTONE,LAPIS,DIAMOND,EMERALD,NETHER_QUARTZ,NETHER_GOLD}_ORES`
   constants, and `BlockTags.ORES` — verify exact names; `c:ores` is the
   convention parent (this mod adds per-ore tags).
9. Render: `RenderPipeline` builder shape (`withDepthTest(false)`);
   the `LevelRenderEvents` constant/callback signature the 26.2 Fabric API
   provides (README lists candidates: `AFTER_TRANSLUCENT`, `AFTER_PARTICLES`,
   `END_OF_RENDER`).
10. `Camera.getPosition(partialTick)`, `BufferSource.getBuffer(Pipeline)`,
    `BufferBuilder.vertex(...)`/`color(...)`/`endVertex()` style,
    `MultiBufferSource.BufferSource.endBatch(...)`.
11. `GuiGraphicsExtractor` + `drawString` signature; `mc.window.getGuiScaledHeight()`.
12. `KeyMapping` constructor/`InputConstants` constants (`KEY_K`, `KEY_NONE`),
    `ClientKeyMappingRegistry.register(...)`.
13. `ClientCommandRegistrationCallback` path and `sendSystemMessage` on sources.
14. `ClientModInitializer` / `ClientTickCallback` (or the 26.2 replacement
    `ClientTickListener`) paths; `mc.gameConfigDirectory`.
15. YACL 3.x screen API (optional; see `ConfigScreenFactory`).
16. `Mc.setScreen(Screen)` naming in 26.2.

Fastest verification: `gradle genSources` (from Fabric Loom) and look up the
symbols above in the decompiled 26.2 sources.
