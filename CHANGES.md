# Ore Radar - fix pass

**Status: NOT compiled.** The authoring sandbox could not reach Maven/Mojang. Only
`OreGeometry` was compiled and tested (plain Java). Everything else is source-reviewed.
Lines marked `// VERIFY` or `TODO(26.2)` need `gradle genSources` / a real build.

## Logic bugs fixed
- Loaded mode kept one ore per chunk (`replaceAll` overwrote) -> per-chunk lists.
- Box colours had alpha 0 (invisible) -> ARGB built in `OreGeometry.argb`; filled alpha now applied.
- Multiplayer gate only blocked Seed Mode -> gate now covers scanning, results, HUD, list command.
- Y window was never used -> `limitY` + window now applied and invalidates the cache when changed.
- Cache/scan state survived world and dimension changes -> reset on level change.
- Quad winding made bow-ties and faces were wrong -> 6 outward CCW faces, tested.
- Geometry was in world space -> emitted camera-relative.
- Seed scan ran chunk generation on the client thread -> runs on the server thread, results via queue.
- Seed scan re-queued everything every 8 blocks, never evicted -> only uncached chunks, nearest first, evicted outside range.
- Loaded mode called `Level.getChunk(x,z)` (returns empty chunks) -> `getChunk(x,z,FULL,false)`, null if absent.
- Seed mode with no integrated server now falls back to Loaded instead of doing nothing.

## Performance
- Sections skipped when empty or palette has no ore (`maybeHas`); block->ore cached (1 lookup, was up to 11 tag checks).
- Snapshot rebuilt lazily (was a full copy per chunk); nearby list rebuilt at most ~4x/s (was sorted every frame).
- Vein filter is a linear flood fill (was a DFS per ore).
- `chunksPerTick` default 4 -> 2 because each batch blocks the integrated server thread.

## Behaviour changes to know about
- Distance is now true 3D distance (was Manhattan); HUD "m" values are real metres.
- Scan area is a circle of chunks rounded up so edge ores are included.
- Mod Menu entrypoint and the YACL stub were removed (no verified 26.2 versions).

## Build/metadata
- Loom plugin id `net.fabricmc.fabric-loom`, `splitEnvironmentSourceSets()`, loader dependency, wrapper properties,
  `fabric.mod.json` (`depends`, client env, name/license/icon), `.properties` comment bug.
- Versions from the Fabric 26.2 announcement (Loader 0.19.3, Loom 1.17, Gradle 9.5.1). Fabric API 0.154.0+26.2 exists on Modrinth.

## Still to do (needs your build)
1. `gradle genSources`, fix remaining compile errors (expect: KeyMapping ctor/category, Fabric key helper,
   `getMinSectionY`, `maybeHas`, `getMinY`, ChunkStatus package).
2. `OreRenderer`: wire the GPU draw per the Fabric 26.2 "Rendering in the World" page (pipeline + StagedVertexBuffer).
3. `HudRenderer.register`: wire the 26.2 HUD API; draw `buildLines()`.
4. Config screen: draw labels if you want them; values already show on the stepper buttons.
5. Gradle wrapper jar/scripts: run `gradle wrapper`.
