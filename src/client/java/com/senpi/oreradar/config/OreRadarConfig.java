package com.senpi.oreradar.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.InstanceCreator;
import com.mojang.logging.LogUtils;
import com.senpi.oreradar.scan.OreType;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** JSON-backed settings (Gson) with clamping so bad file values cannot break scanning/rendering. */
public final class OreRadarConfig {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final int DISTANCE_MIN = 8;
    public static final int DISTANCE_MAX = 256;
    public static final int DISTANCE_DEFAULT = 64;

    public boolean enabled = true;
    /** When true, scanning/rendering is disabled on multiplayer servers (singleplayer/LAN only).
     *  Default is false now so Ore Radar works on any server. Set to true in oreradar.json to opt back in. */
    public boolean disableOnMultiplayer = false;
    public boolean seedMode = true;
    public int distance = DISTANCE_DEFAULT;    // blocks, [8, 256]
    public boolean limitY = false;             // when true, only scan [yMin, yMax]
    public int yMin = -64;
    public int yMax = 16;
    public int chunksPerTick = 2;              // seed-mode chunks requested per client tick
    public long scanTimeBudgetMs = 2L;         // server-side budget per seed-mode batch
    public int minVeinSize = 1;
    public boolean outlines = true;
    public boolean showFilled = true;
    public int filledAlphaPercent = 25;        // 0..100
    public boolean showTracers = false;
    public boolean showLabels = true;
    public int maxLabels = 8;
    public int maxBoxes = 3000;
    public boolean hudAtTop = true;
    public Map<String, Boolean> ores = new HashMap<>();
    public Map<String, Integer> colors = new HashMap<>();   // 0xRRGGBB overrides
    public Map<String, Long> seeds = new HashMap<>();       // world key (see WorldKey) -> remembered seed

    public int getDistance() { return clamp(distance, DISTANCE_MIN, DISTANCE_MAX); }

    public void setDistance(int blocks) { distance = clamp(blocks, DISTANCE_MIN, DISTANCE_MAX); }

    public int getMinVeinSize() { return clamp(minVeinSize, 1, 64); }

    /** Configured window clamped to the level's inclusive [levelMin, levelMax], swapped if inverted. */
    public int[] resolveYRange(int levelMin, int levelMax) {
        int a = clamp(yMin, levelMin, levelMax);
        int b = clamp(yMax, levelMin, levelMax);
        return new int[]{Math.min(a, b), Math.max(a, b)};
    }

    public float getFilledAlpha() { return clamp(filledAlphaPercent, 0, 100) / 100f; }

    public int maxBoxesClamped() { return Math.max(0, maxBoxes); }

    public int maxLabelsClamped() { return Math.max(0, maxLabels); }

    public boolean isOreEnabled(OreType type) {
        Boolean v = ores.get(type.id);
        return v == null || v;
    }

    public void setOreEnabled(OreType type, boolean on) { ores.put(type.id, on); }

    /** 0xRRGGBB colour for an ore (override or default). */
    public int colorFor(OreType type) {
        Integer c = colors.get(type.id);
        return c != null ? c : type.color;
    }

    /** Remembered seed for a world/server key, or null. */
    public Long getSeed(String worldKey) { return worldKey == null ? null : seeds.get(worldKey); }

    public void setSeed(String worldKey, long seed) { seeds.put(worldKey, seed); }

    public void clearSeed(String worldKey) { seeds.remove(worldKey); }

    /** Loads over this instance; keeps defaults if the file is missing or unreadable. */
    public void load(Path file) {
        if (!Files.isRegularFile(file)) return;
        Gson gson = new GsonBuilder()
                .registerTypeAdapter(OreRadarConfig.class, (InstanceCreator<OreRadarConfig>) t -> this)
                .create();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            gson.fromJson(reader, OreRadarConfig.class); // fills this instance in place; null for an empty file
        } catch (Exception e) {
            LOGGER.warn("[Ore Radar] could not load config {}; using defaults", file, e);
        }
        if (ores == null) ores = new HashMap<>();
        if (colors == null) colors = new HashMap<>();
        if (seeds == null) seeds = new HashMap<>();
        validate();
    }

    public void save(Path file) {
        validate();
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(this) + "\n");
        } catch (IOException e) {
            LOGGER.warn("[Ore Radar] could not save config {}", file, e);
        }
    }

    public void validate() {
        distance = clamp(distance, DISTANCE_MIN, DISTANCE_MAX);
        yMin = clamp(yMin, -2048, 2048);
        yMax = clamp(yMax, -2048, 2048);
        chunksPerTick = clamp(chunksPerTick, 0, 16);
        scanTimeBudgetMs = Math.max(0L, Math.min(50L, scanTimeBudgetMs));
        minVeinSize = clamp(minVeinSize, 1, 64);
        filledAlphaPercent = clamp(filledAlphaPercent, 0, 100);
        maxLabels = clamp(maxLabels, 0, 64);
        maxBoxes = clamp(maxBoxes, 0, 5000);
        colors.values().removeIf(c -> c == null || c < 0 || c > 0xFFFFFF);
        ores.values().removeIf(v -> v == null);
        seeds.values().removeIf(v -> v == null);
    }

    private static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
