package com.senpi.oreradar.scan;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Detectable ores. Vanilla block tags cover the overworld ores (deepslate
 * variants included); the three nether ores are matched by block.
 * Results are cached per Block so a chunk scan costs one map lookup per ore-like
 * block instead of up to eleven tag checks per block.
 */
public enum OreType {
    COAL("coal_ore", 0x2B2B2B, s -> s.is(BlockTags.COAL_ORES)),
    IRON("iron_ore", 0xB8860B, s -> s.is(BlockTags.IRON_ORES)),
    COPPER("copper_ore", 0xCD7F32, s -> s.is(BlockTags.COPPER_ORES)),
    GOLD("gold_ore", 0xFFD700, s -> s.is(BlockTags.GOLD_ORES)),
    REDSTONE("redstone_ore", 0x8B0000, s -> s.is(BlockTags.REDSTONE_ORES)),
    LAPIS("lapis_ore", 0x0F2350, s -> s.is(BlockTags.LAPIS_ORES)),
    DIAMOND("diamond_ore", 0x1EA0DC, s -> s.is(BlockTags.DIAMOND_ORES)),
    EMERALD("emerald_ore", 0x50C878, s -> s.is(BlockTags.EMERALD_ORES)),
    NETHER_QUARTZ("nether_quartz_ore", 0xE0E0E0, s -> s.is(Blocks.NETHER_QUARTZ_ORE)),
    NETHER_GOLD("nether_gold_ore", 0xE6B55C, s -> s.is(Blocks.NETHER_GOLD_ORE)),
    ANCIENT_DEBRIS("ancient_debris", 0x6E4C2F, s -> s.is(Blocks.ANCIENT_DEBRIS));

    private static final ConcurrentHashMap<Block, Optional<OreType>> BY_BLOCK = new ConcurrentHashMap<>();

    public final String id;
    public final String displayName;
    public final int color; // 0xRRGGBB, no alpha
    private final Predicate<BlockState> matcher;

    OreType(String id, int color, Predicate<BlockState> matcher) {
        this.id = id;
        this.displayName = id.replace('_', ' ');
        this.color = color;
        this.matcher = matcher;
    }

    /** Ore type of a block state, or null. Safe to call from any thread. */
    public static OreType of(BlockState state) {
        return BY_BLOCK.computeIfAbsent(state.getBlock(), OreType::classify).orElse(null);
    }

    public static boolean isOre(BlockState state) {
        return of(state) != null;
    }

    /** Tags can change on datapack reload; call when joining a world. */
    public static void clearCache() {
        BY_BLOCK.clear();
    }

    private static Optional<OreType> classify(Block block) {
        BlockState state = block.defaultBlockState();
        for (OreType t : values()) {
            if (t.matcher.test(state)) return Optional.of(t);
        }
        return Optional.empty();
    }

    public static OreType byId(String id) {
        for (OreType t : values()) {
            if (t.id.equalsIgnoreCase(id)) return t;
        }
        return null;
    }
}
