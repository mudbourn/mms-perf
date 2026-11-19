package info.mudbourn.mmsperf.compat;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;

public final class BwgBiomeCache {

    private static final int MAX_ENTRIES = 65536;

    private static final AtomicLong HITS = new AtomicLong();
    private static final AtomicLong MISSES = new AtomicLong();

    private static final ThreadLocal<State> STATE = new ThreadLocal<>();

    private static final class State {
        int depth;
        BiomeResolver source;
        final Long2ObjectOpenHashMap<Holder<Biome>> biomes = new Long2ObjectOpenHashMap<>();
    }

    // Opens a caching scope on the current thread.
    public static void enter() {
        State state = STATE.get();
        if (state == null) {
            state = new State();
            STATE.set(state);
        }
        state.depth++;
    }

    // Drops any scope left open on the current thread.
    public static void reset() {
        STATE.remove();
    }

    // Closes a caching scope, dropping the cache when the last pass of the chunk ends.
    public static void exit(boolean release) {
        State state = STATE.get();
        if (state == null) {
            return;
        }
        state.depth--;
        if (state.depth <= 0) {
            if (release) {
                STATE.remove();
            } else {
                state.depth = 0;
            }
        }
    }

    // Wraps a source so its lookups go through the cache.
    public static BiomeResolver wrap(BiomeResolver source) {
        return (x, y, z) -> lookup(source, x, y, z);
    }

    // Resolves a noise biome, memoized per source while a scope is open.
    public static Holder<Biome> lookup(BiomeResolver source, int x, int y, int z) {
        State state = STATE.get();
        if (state == null || state.depth == 0) {
            return source.getNoiseBiome(x, y, z);
        }
        if (state.source != source) {
            state.source = source;
            state.biomes.clear();
        }
        long key = BlockPos.asLong(x, y, z);
        Holder<Biome> biome = state.biomes.get(key);
        if (biome != null) {
            HITS.incrementAndGet();
        } else {
            MISSES.incrementAndGet();
            biome = source.getNoiseBiome(x, y, z);
            if (state.biomes.size() >= MAX_ENTRIES) {
                state.biomes.clear();
            }
            state.biomes.put(key, biome);
        }
        return biome;
    }

    // Lookups served from the cache and resolved by the source.
    public static String summary() {
        return "bwg biome cache hits=" + HITS.get() + " misses=" + MISSES.get();
    }

    private BwgBiomeCache() {
    }
}
