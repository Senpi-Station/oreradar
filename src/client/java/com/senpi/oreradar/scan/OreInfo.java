package com.senpi.oreradar.scan;

import net.minecraft.core.BlockPos;

/** One detected ore block. */
public record OreInfo(BlockPos pos, OreType type) {}
