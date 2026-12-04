package com.senpi.oreradar.scan;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Detectable ores. Matches blocks directly by block instance (covers both stone
 * and deepslate variants). Results are cached per Block so a chunk scan costs one
 * map lookup per ore-like block instead of repeated comparisons per block.
 */
public enum OreType {
    COAL("coal_ore", 0x2B2B2B, s -> s.getBlock() == Blocks.COAL_ORE || s.getBlock() == Blocks.DEEPSLATE_COAL_ORE),
    IRON("iron_ore", 0xB8860B, s -> s.getBlock() == Blocks.IRON_ORE || s.getBlock() == Blocks.DEEPSLATE_IRON_ORE),
    COPPER("copper_ore", 0xCD7F32, s -> s.getBlock() == Blocks.COPPER_ORE || s.getBlock() == Blocks.DEEPSLATE_COPPER_ORE),
    GOLD("gold_ore", 0xFFD700, s -> s.getBlock() == Blocks.GOLD_ORE || s.getBlock() == Blocks.DEEPSLATE_GOLD_ORE),
    REDSTONE("redstone_ore", 0x8B0000, s -> s.getBlock() == Blocks.REDSTONE_ORE || s.getBlock() == Blocks.DEEPSLATE_REDSTONE_ORE),
    LAPIS("lapis_ore", 0x0F2350, s -> s.getBlock() == Blocks.LAPIS_ORE || s.getBlock() == Blocks.DEEPSLATE_LAPIS_ORE),
    DIAMOND("diamond_ore", 0x1EA0DC, s -> s.getBlock() == Blocks.DIAMOND_ORE || s.getBlock() == Blocks.DEEPSLATE_DIAMOND_ORE),
    EMERALD("emerald_ore", 0x50C878, s -> s.getBlock() == Blocks.EMERALD_ORE || s.getBlock() == Blocks.DEEPSLATE_EMERALD_ORE),
    NETHER_QUARTZ("nether_quartz_ore", 0xE0E0E0, s -> s.getBlock() == Blocks.NETHER_QUARTZ_ORE),
    NETHER_GOLD("nether_gold_ore", 0xE6B55C, s -> s.getBlock() == Blocks.NETHER_GOLD_ORE),
    ANCIENT_DEBRIS("ancient_debris", 0x6E4C2F, s -> s.getBlock() == Blocks.ANCIENT_DEBRIS);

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
