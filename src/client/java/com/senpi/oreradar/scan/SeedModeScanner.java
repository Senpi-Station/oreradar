package com.senpi.oreradar.scan;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Seed mode: asks the integrated server's real chunk generator for chunks up to
 * the FEATURES stage (where ores are placed), so ores are exact even in chunks
 * nobody has visited. Note this really generates and saves those chunks.
 *
 * Threading: chunk access happens on the server thread via server.execute().
 * Results come back through a queue and are applied to the cache on the client
 * thread, so the cache itself needs no locking. At most one batch is in flight.
 */
public final class SeedModeScanner {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Result(int epoch, int cx, int cz, List<OreInfo> ores) {}

    private final Minecraft mc = Minecraft.getInstance();
    private final Deque<int[]> pending = new ArrayDeque<>(); // client thread only
    private final ConcurrentLinkedQueue<Result> results = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<int[]> unfinished = new ConcurrentLinkedQueue<>(); // cut off by the time budget
    private final AtomicBoolean inFlight = new AtomicBoolean(false);
    private final AtomicInteger epoch = new AtomicInteger();

    /** Queues uncached chunks within {@code radiusChunks} (circle), nearest first. */
    public void scheduleAround(int cx, int cz, int radiusChunks, OreCache cache) {
        pending.clear();
        List<int[]> todo = new ArrayList<>();
        int r2 = radiusChunks * radiusChunks;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                if (dx * dx + dz * dz > r2) continue;
                if (cache.hasChunk(cx + dx, cz + dz)) continue;
                todo.add(new int[]{cx + dx, cz + dz, dx * dx + dz * dz});
            }
        }
        todo.sort((a, b) -> Integer.compare(a[2], b[2]));
        pending.addAll(todo);
    }

    public boolean hasPending() {
        return !pending.isEmpty() || inFlight.get() || !results.isEmpty() || !unfinished.isEmpty();
    }

    /** Discards queued work and any results still in flight. */
    public void clear() {
        epoch.incrementAndGet();
        pending.clear();
        results.clear();
        unfinished.clear();
    }

    /** Client tick: apply finished results, then start the next batch if idle. */
    public void pump(OreCache cache, int maxChunks, long budgetMs, int yMin, int yMax) {
        int current = epoch.get();
        Result r;
        while ((r = results.poll()) != null) {
            if (r.epoch() == current) cache.putChunk(r.cx(), r.cz(), r.ores());
        }
        int[] back;
        while ((back = unfinished.poll()) != null) pending.addFirst(back);
        if (pending.isEmpty() || maxChunks <= 0) return;

        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.level == null) {
            pending.clear();
            return;
        }
        if (!inFlight.compareAndSet(false, true)) return;

        ResourceKey<Level> dimension = mc.level.dimension();
        List<int[]> batch = new ArrayList<>(maxChunks);
        for (int i = 0; i < maxChunks && !pending.isEmpty(); i++) batch.add(pending.poll());

        server.execute(() -> {
            try {
                ServerLevel level = server.getLevel(dimension);
                if (level == null) return;
                ServerChunkCache source = level.getChunkSource();
                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0, budgetMs));
                for (int i = 0; i < batch.size(); i++) {
                    int[] c = batch.get(i);
                    if (i > 0 && System.nanoTime() >= deadline) {
                        if (epoch.get() == current) unfinished.add(c); // retry next tick
                        continue;
                    }
                    // VERIFY signature in 26.2: getChunk(int, int, ChunkStatus, boolean) -> ChunkAccess
                    ChunkAccess chunk = source.getChunk(c[0], c[1], ChunkStatus.FEATURES, true);
                    if (chunk != null) results.add(new Result(current, c[0], c[1], ChunkOres.collect(chunk, c[0], c[1], yMin, yMax)));
                }
            } catch (RuntimeException e) {
                LOGGER.warn("[Ore Radar] seed scan batch failed", e);
            } finally {
                inFlight.set(false);
            }
        });
    }
}
