package com.senpi.oreradar.scan;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.StructureManager;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Client-side seed-based chunk scanner. Works without an integrated server,
 * allowing Ore Radar to use a player-provided seed on multiplayer servers.
 *
 * Uses {@link NoiseBasedChunkGenerator} with vanilla overworld noise settings
 * and the player-provided seed to generate terrain chunks client-side, then
 * scans those chunks for ore blocks.
 *
 * IMPORTANT LIMITATION: Ores in Minecraft are placed by *features* during chunk
 * generation (the FEATURES stage), which requires server-side objects
 * ({@link StructureManager}, {@link net.minecraft.server.level.WorldGenRegion})
 * that a pure client does not have. Client-side generation can generate base
 * terrain (stone, dirt, gravel) but cannot reliably place feature-placed ores
 * (coal, iron, diamond, gold, etc.). This means client-side seed mode on
 * multiplayer will find VERY FEW ores — usually none.
 *
 * For exact ores on multiplayer, the server must share its seed. Loaded Chunks
 * Mode only shows ores the client has already received (useless on anti-xray
 * servers that hide ores).
 *
 * On singleplayer / LAN (integrated server present), seed mode works perfectly
 * because it uses the server's real chunk generator at the FEATURES stage.
 *
 * Threading: all methods are called from the client thread via {@link OreScanner.tick()}.
 */
public final class ClientSeedScanner {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Minecraft mc = Minecraft.getInstance();

    private NoiseBasedChunkGenerator generator;
    private RandomState randomState;
    private StructureManager structureManager;
    private long lastSeed = Long.MIN_VALUE;

    /** Scan one chunk for ores using client-side seed generation. */
    public List<OreInfo> scanChunk(int cx, int cz, int yMin, int yMax, long seed) {
        // Recreate generator when the seed changes
        if (generator == null || lastSeed != seed) {
            generator = createGenerator(seed);
            randomState = createRandomState(seed);
            structureManager = createStructureManager();
            lastSeed = seed;
        }
        if (generator == null || randomState == null || mc.level == null) {
            return List.of();
        }

        List<OreInfo> ores = new ArrayList<>();
        try {
            // Try to create a LevelChunk and run the generation pipeline.
            // buildSurface / applyCarvers may throw with null WorldGenRegion /
            // BiomeManager — those are caught below.
            LevelChunk chunk = new LevelChunk(mc.level,
                    new net.minecraft.world.level.ChunkPos(cx, cz));

            try {
                generator.fillFromNoise(Blender.empty(), randomState, structureManager, chunk)
                        .join(); // block briefly; generation is fast for one chunk
            } catch (Exception e) {
                LOGGER.debug("[Ore Radar] fillFromNoise failed for chunk {},{}", cx, cz, e);
            }
            try {
                generator.buildSurface(chunk, null, randomState, structureManager, null,
                        Blender.empty(), java.util.Set.of());
            } catch (Exception e) {
                LOGGER.debug("[Ore Radar] buildSurface failed for chunk {},{}", cx, cz, e);
            }
            try {
                generator.applyCarvers(null, seed, randomState, null, structureManager, chunk);
            } catch (Exception e) {
                LOGGER.debug("[Ore Radar] applyCarvers failed for chunk {},{}", cx, cz, e);
            }

            // Scan the generated chunk for ores.
            // Note: feature-placed ores (coal, iron, diamond, etc.) will NOT
            // appear because client-side generation cannot run feature placement.
            // Only terrain-integrated blocks (if any) will be found.
            int levelMinY = mc.level.getMinY();
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int bx = cx * 16 + x;
                    int bz = cz * 16 + z;
                    for (int y = yMin; y <= yMax; y++) {
                        net.minecraft.world.level.block.state.BlockState state =
                                chunk.getBlockState(new BlockPos(bx, y, bz));
                        OreType type = OreType.of(state);
                        if (type != null) {
                            ores.add(new OreInfo(new BlockPos(bx, y, bz), type));
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.debug("[Ore Radar] could not generate chunk {},{} seed={}",
                    cx, cz, seed, e);
            // Fallback: scan base terrain columns via getBaseColumn().
            // This generates terrain but will NOT find feature-placed ores.
            try {
                LevelHeightAccessor level = mc.level;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        int bx = cx * 16 + x;
                        int bz = cz * 16 + z;
                        net.minecraft.world.level.NoiseColumn column =
                                generator.getBaseColumn(bx, bz, level, randomState);
                        int columnHeight = level.getHeight();
                        for (int y = yMin; y <= yMax; y++) {
                            if (column == null || y - level.getMinY() < 0 ||
                                    y - level.getMinY() >= columnHeight) continue;
                            net.minecraft.world.level.block.state.BlockState state =
                                    column.getBlock(y - level.getMinY());
                            OreType type = OreType.of(state);
                            if (type != null) {
                                ores.add(new OreInfo(new BlockPos(bx, y, bz), type));
                            }
                        }
                    }
                }
            } catch (Exception ex) {
                LOGGER.warn("[Ore Radar] client seed scan failed for chunk {},{} seed={}",
                        cx, cz, seed, ex);
            }
        }
        return ores;
    }

    public boolean hasGenerator() {
        return generator != null;
    }

    /** Create a NoiseBasedChunkGenerator with vanilla overworld settings for the given seed. */
    private NoiseBasedChunkGenerator createGenerator(long seed) {
        try {
            RegistryAccess access = mc.level.registryAccess();

            Optional<Holder.Reference<Biome>> biomeOpt =
                    access.lookupOrThrow(Registries.BIOME)
                            .get(ResourceKey.create(Registries.BIOME,
                                    Identifier.fromNamespaceAndPath("minecraft", "plains")));
            if (biomeOpt.isEmpty()) return null;
            BiomeSource biomeSource = new FixedBiomeSource(biomeOpt.get());

            Optional<Holder.Reference<NoiseGeneratorSettings>> settingsOpt =
                    access.lookupOrThrow(Registries.NOISE_SETTINGS)
                            .get(NoiseGeneratorSettings.OVERWORLD);
            if (settingsOpt.isEmpty()) return null;

            return new NoiseBasedChunkGenerator(biomeSource, settingsOpt.get());
        } catch (Exception e) {
            LOGGER.warn("[Ore Radar] could not create client seed generator for seed={}", seed, e);
            return null;
        }
    }

    /** Create a RandomState for client-side generation with the given seed. */
    private RandomState createRandomState(long seed) {
        try {
            RegistryAccess access = mc.level.registryAccess();
            return RandomState.create(
                    access,
                    NoiseGeneratorSettings.OVERWORLD,
                    seed);
        } catch (Exception e) {
            LOGGER.warn("[Ore Radar] could not create random state for seed={}", seed, e);
            return null;
        }
    }

    /** Create a StructureManager for feature placement (may be limited client-side). */
    private StructureManager createStructureManager() {
        try {
            return new StructureManager(mc.level, new WorldOptions(0, false, false), null);
        } catch (Exception e) {
            LOGGER.debug("[Ore Radar] could not create StructureManager for client seed gen", e);
            return null;
        }
    }
}
