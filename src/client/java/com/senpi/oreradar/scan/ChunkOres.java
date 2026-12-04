package com.senpi.oreradar.scan;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;

/** Shared chunk scan used by both scan modes. */
final class ChunkOres {
    private ChunkOres() {}

    /**
     * Collects ores in [yMin, yMax] (inclusive). Whole sections are skipped when
     * they are empty or their palette contains no ore block, which is the
     * common case and removes most of the per-block work.
     */
    static List<OreInfo> collect(ChunkAccess chunk, int cx, int cz, int yMin, int yMax) {
        List<OreInfo> out = new ArrayList<>();
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSectionY(); // VERIFY name in 26.2 (was getMinSection)
        int bx = cx << 4;
        int bz = cz << 4;
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir()) continue;
            int baseY = (minSection + i) << 4;
            if (baseY + 15 < yMin || baseY > yMax) continue;
            if (!section.maybeHas(OreType::isOre)) continue; // VERIFY: LevelChunkSection#maybeHas(Predicate)
            for (int ly = 0; ly < 16; ly++) {
                int y = baseY + ly;
                if (y < yMin || y > yMax) continue;
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        BlockState state = section.getBlockState(lx, ly, lz);
                        OreType type = OreType.of(state);
                        if (type != null) out.add(new OreInfo(new BlockPos(bx + lx, y, bz + lz), type));
                    }
                }
            }
        }
        return out;
    }
}
