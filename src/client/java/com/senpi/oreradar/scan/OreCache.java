package com.senpi.oreradar.scan;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;

/**
 * Ore positions per chunk. Client-thread only: background scans hand results
 * back through a queue (see SeedModeScanner), never write here directly.
 * The flat snapshot is rebuilt lazily, once per read after a change.
 */
public final class OreCache {
    private final Long2ObjectOpenHashMap<List<OreInfo>> chunks = new Long2ObjectOpenHashMap<>();
    private List<OreInfo> snapshot = List.of();
    private boolean dirty;
    private int version;

    public static long key(int cx, int cz) {
        return (cx & 0xFFFFFFFFL) | ((long) cz << 32);
    }

    private static int keyX(long key) { return (int) key; }
    private static int keyZ(long key) { return (int) (key >> 32); }

    public void putChunk(int cx, int cz, List<OreInfo> ores) {
        chunks.put(key(cx, cz), List.copyOf(ores));
        changed();
    }

    public boolean hasChunk(int cx, int cz) {
        return chunks.containsKey(key(cx, cz));
    }

    /** Drops chunks farther than {@code radius} chunks (square) from the centre. */
    public void retainWithin(int cx, int cz, int radius) {
        boolean removed = chunks.keySet().removeIf(k ->
                Math.abs(keyX(k) - cx) > radius || Math.abs(keyZ(k) - cz) > radius);
        if (removed) changed();
    }

    public void clear() {
        if (chunks.isEmpty()) return;
        chunks.clear();
        changed();
    }

    /** Incremented on every change; lets readers skip work when nothing moved. */
    public int version() { return version; }

    /** Flat view of all cached ores. Do not mutate. */
    public List<OreInfo> getSnapshot() {
        if (dirty) {
            List<OreInfo> out = new ArrayList<>();
            for (Long2ObjectMap.Entry<List<OreInfo>> e : chunks.long2ObjectEntrySet()) out.addAll(e.getValue());
            snapshot = out;
            dirty = false;
        }
        return snapshot;
    }

    private void changed() {
        dirty = true;
        version++;
    }
}
