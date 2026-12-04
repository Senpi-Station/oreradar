package com.senpi.oreradar.scan;

import com.senpi.oreradar.OreRadarClient;
import com.senpi.oreradar.config.OreRadarConfig;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Orchestrates scanning. All state is client-thread only.
 *
 * Fairness gate: when {@code disableOnMultiplayer} is on (default) NOTHING runs
 * unless the client hosts an integrated server - this covers both scan modes,
 * the cached results handed to the renderer/HUD, and commands.
 *
 * Multiplayer seed mode: when {@code disableOnMultiplayer} is off and the player
 * has saved a seed for the current server via {@code /oreradar seed <value>},
 * seed mode is available client-side (best-effort; see {@link ClientSeedScanner}).
 */
public final class OreScanner {
    public enum Mode { SEED, LOADED }

    private static final int RESCAN_DISTANCE = 8;     // blocks moved before re-scanning
    private static final int REFRESH_MIN_TICKS = 5;   // throttle for rebuilding the nearby list
    private static final int REFRESH_FORCE_TICKS = 20; // picks up config toggles

    private final Minecraft mc = Minecraft.getInstance();
    private final OreRadarConfig config;
    private final OreCache cache = new OreCache();
    private final SeedModeScanner seedScanner = new SeedModeScanner();

    private ClientLevel lastLevel;
    private boolean lastEffectiveSeed;
    private int lastWindowKey;
    private BlockPos scanCenter;
    private boolean forceRescan;

    private List<OreInfo> nearby = List.of();
    private BlockPos nearbyPos;
    private int nearbyCacheVersion = -1;
    private int ticksSinceRefresh;

    public OreScanner(OreRadarConfig config) {
        this.config = config;
    }

    /**
     * Seed mode needs the integrated server; on multiplayer with a remembered seed,
     * client-side seed scanning is used instead (best-effort).
     */
    public Mode currentMode() {
        if (config.seedMode) {
            if (mc.getSingleplayerServer() != null) return Mode.SEED;
            // On multiplayer, seed mode is available when a seed is saved for this server.
            OptionalLong seed = currentSeed();
            if (seed.isPresent()) return Mode.SEED;
        }
        return Mode.LOADED;
    }

    public boolean isScanning() { return seedScanner.hasPending(); }

    public void forceRescanNow() { forceRescan = true; }

    /** True when the gate allows scanning/rendering right now. */
    public boolean isAllowed() {
        return !config.disableOnMultiplayer || mc.getSingleplayerServer() != null;
    }

    /** Remembered seed for the current world/server, or empty if none saved. */
    private OptionalLong currentSeed() {
        String key = WorldKey.current();
        if (key == null) return OptionalLong.empty();
        Long seed = OreRadarClient.getConfig().getSeed(key);
        return seed == null ? OptionalLong.empty() : OptionalLong.of(seed);
    }

    /** Ores to draw / list: sorted nearest first. Rebuilt at most a few times per second. */
    public List<OreInfo> getNearbyOres() { return nearby; }

    public void tick() {
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            reset();
            OreType.clearCache();
        }
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) return;
        if (!config.enabled || !isAllowed()) {
            nearby = List.of();
            return;
        }

        boolean seed = currentMode() == Mode.SEED;
        int[] range = yRange(mc.level);
        int windowKey = Objects.hash(config.limitY, range[0], range[1]);
        if (seed != lastEffectiveSeed || windowKey != lastWindowKey) {
            lastEffectiveSeed = seed;
            lastWindowKey = windowKey;
            forceRescan = true;
        }

        BlockPos pos = player.blockPosition();
        boolean moved = scanCenter == null || pos.distManhattan(scanCenter) > RESCAN_DISTANCE;
        if (forceRescan) {
            reset();
            moved = true;
        }
        if (moved) startScan(pos, seed, range);
        if (seed) {
            OptionalLong currentSeed = currentSeed();
            seedScanner.pump(cache, config.chunksPerTick, config.scanTimeBudgetMs, range[0], range[1], currentSeed);
        }

        refreshNearby(pos);
    }

    private void reset() {
        cache.clear();
        seedScanner.clear();
        scanCenter = null;
        forceRescan = false;
        nearby = List.of();
        nearbyPos = null;
        nearbyCacheVersion = -1;
    }

    private void startScan(BlockPos pos, boolean seed, int[] range) {
        scanCenter = pos;
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        int radius = (config.getDistance() + 15) >> 4; // round up so edge ores are covered
        cache.retainWithin(cx, cz, radius + 1);
        if (seed) {
            seedScanner.scheduleAround(cx, cz, radius, cache);
        } else {
            scanLoaded(cx, cz, radius, range);
        }
    }

    /** Loaded mode: re-reads chunks the client already has. Never forces generation. */
    private void scanLoaded(int cx, int cz, int radius, int[] range) {
        cache.clear();
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > r2) continue;
                // VERIFY: LevelReader#getChunk(int, int, ChunkStatus, boolean) returns null if absent
                ChunkAccess chunk = mc.level.getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                cache.putChunk(cx + dx, cz + dz, ChunkOres.collect(chunk, cx + dx, cz + dz, range[0], range[1]));
            }
        }
    }

    /** Inclusive Y range to scan: whole level, or the configured window clamped to it. */
    private int[] yRange(ClientLevel level) {
        int min = level.getMinY(); // VERIFY name in 26.2 (was getMinBuildHeight)
        int max = min + level.getHeight() - 1;
        return config.limitY ? config.resolveYRange(min, max) : new int[]{min, max};
    }

    private void refreshNearby(BlockPos pos) {
        ticksSinceRefresh++;
        boolean changed = cache.version() != nearbyCacheVersion || !pos.equals(nearbyPos);
        if (!(changed && ticksSinceRefresh >= REFRESH_MIN_TICKS) && ticksSinceRefresh < REFRESH_FORCE_TICKS) return;
        ticksSinceRefresh = 0;
        nearbyPos = pos;
        nearbyCacheVersion = cache.version();

        long r = config.getDistance();
        long r2 = r * r;
        List<OreInfo> list = new ArrayList<>();
        for (OreInfo info : cache.getSnapshot()) {
            if (!config.isOreEnabled(info.type())) continue;
            if (distSq(info.pos(), pos) <= r2) list.add(info);
        }
        list.sort((a, b) -> Long.compare(distSq(a.pos(), pos), distSq(b.pos(), pos)));
        nearby = filterByVeinSize(list, config.getMinVeinSize());
    }

    private static long distSq(BlockPos a, BlockPos b) {
        long dx = a.getX() - b.getX(), dy = a.getY() - b.getY(), dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Drops ore groups smaller than {@code min}. Groups are 26-connected
     * (diagonals count), found in one linear pass with a flood fill.
     */
    static List<OreInfo> filterByVeinSize(List<OreInfo> ores, int min) {
        if (min <= 1 || ores.isEmpty()) return ores;
        int n = ores.size();
        Long2IntOpenHashMap index = new Long2IntOpenHashMap(n * 2);
        index.defaultReturnValue(-1);
        for (int i = 0; i < n; i++) index.put(ores.get(i).pos().asLong(), i);

        boolean[] seen = new boolean[n];
        boolean[] keep = new boolean[n];
        int[] queue = new int[n];
        for (int s = 0; s < n; s++) {
            if (seen[s]) continue;
            int head = 0, tail = 0;
            queue[tail++] = s;
            seen[s] = true;
            while (head < tail) {
                BlockPos p = ores.get(queue[head++]).pos();
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if ((dx | dy | dz) == 0) continue;
                            int j = index.get(BlockPos.asLong(p.getX() + dx, p.getY() + dy, p.getZ() + dz));
                            if (j >= 0 && !seen[j]) {
                                seen[j] = true;
                                queue[tail++] = j;
                            }
                        }
                    }
                }
            }
            if (tail >= min) for (int k = 0; k < tail; k++) keep[queue[k]] = true;
        }
        List<OreInfo> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (keep[i]) out.add(ores.get(i));
        return out;
    }
}
