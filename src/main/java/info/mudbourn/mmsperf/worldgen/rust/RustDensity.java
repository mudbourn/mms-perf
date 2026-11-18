package info.mudbourn.mmsperf.worldgen.rust;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsperf.MmsPerf;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

// Samples the chunk fill density in the native evaluator, optionally checking it against the Java result.
public final class RustDensity {

    private static final Object UNSUPPORTED = new Object();

    private static final Map<DensitySampler, Object> PLANS = new IdentityHashMap<>();
    private static final Map<String, Integer> UNSUPPORTED_TYPES = new ConcurrentHashMap<>();
    private static final AtomicLong ACCEPTED = new AtomicLong();
    private static final AtomicLong FALLBACK_BLEND = new AtomicLong();
    private static final AtomicLong FALLBACK_STRUCTURE = new AtomicLong();
    private static final AtomicLong FALLBACK_UNSUPPORTED = new AtomicLong();
    private static final AtomicLong FALLBACK_ERROR = new AtomicLong();
    private static final AtomicLong SHADOW_CHECKED = new AtomicLong();
    private static final AtomicLong SHADOW_MISMATCHED = new AtomicLong();
    private static final AtomicLong VALUES_MISMATCHED = new AtomicLong();
    private static final AtomicLong RUST_NANOS = new AtomicLong();
    private static final AtomicLong JAVA_NANOS = new AtomicLong();
    private static final AtomicBoolean DISABLED = new AtomicBoolean();

    private RustDensity() {
    }

    // Registers the plan cleanup on server stop.
    public static void init() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> release());
    }

    private static boolean enabled() {
        return RustNative.loaded() && !DISABLED.get() && !"off".equals(MmsPerf.config.rust.noiseMode);
    }

    private static synchronized void release() {
        if (total() > 0) {
            MmsPerf.LOG.info("Final {}", summary());
        }
        for (Object plan : PLANS.values()) {
            if (plan instanceof Long handle) {
                RustNative.freeDensity(handle);
            }
        }
        PLANS.clear();
    }

    private static synchronized Object plan(DensitySampler sampler) {
        Object known = PLANS.get(sampler);
        if (known != null) {
            return known;
        }
        Object plan = UNSUPPORTED;
        try {
            DensityTranslator.Translation translation = DensityTranslator.translate(sampler);
            long handle = RustNative.createDensity(translation.program());
            if (handle != 0) {
                plan = handle;
                MmsPerf.LOG.info(
                    "Rust density translated: {} nodes, {} noise stacks",
                    translation.nodes(),
                    translation.stacks()
                );
            } else {
                UNSUPPORTED_TYPES.merge("program rejected by native parser", 1, Integer::sum);
            }
        } catch (DensityTranslator.UnsupportedException e) {
            UNSUPPORTED_TYPES.merge(e.getMessage(), 1, Integer::sum);
            MmsPerf.LOG.info("Rust density left on vanilla, no native form for {}", e.getMessage());
        }
        PLANS.put(sampler, plan);
        return plan;
    }

    // Replaces or checks the root density volume sample of a chunk fill.
    public static ScopedDensityBuffer sample(
        DensitySampler.Bound bound,
        DensityVolume volume,
        Operation<ScopedDensityBuffer> original
    ) {
        if (!enabled()) {
            return original.call(bound, volume);
        }
        if (!(plan(bound.sampler()) instanceof Long handle)) {
            FALLBACK_UNSUPPORTED.incrementAndGet();
            return original.call(bound, volume);
        }
        SamplerContext context = bound.context();
        Blender blender = context.getField(Blender.CONTEXT_KEY);
        if (blender != null && !blender.isEmpty()) {
            FALLBACK_BLEND.incrementAndGet();
            return original.call(bound, volume);
        }
        Beardifier beardifier = context.getField(Beardifier.CONTEXT_KEY);
        if (beardifier != null && beardifier != Beardifier.EMPTY) {
            FALLBACK_STRUCTURE.incrementAndGet();
            return original.call(bound, volume);
        }
        float[] values;
        try {
            long start = System.nanoTime();
            values = RustNative.sampleDensity(handle, volumeInts(volume));
            RUST_NANOS.addAndGet(System.nanoTime() - start);
        } catch (RuntimeException | LinkageError e) {
            values = null;
            failed(e.toString());
        }
        if (values == null || values.length != volume.size()) {
            FALLBACK_ERROR.incrementAndGet();
            return original.call(bound, volume);
        }
        if ("shadow".equals(MmsPerf.config.rust.noiseMode)) {
            long start = System.nanoTime();
            ScopedDensityBuffer javaBuffer = original.call(bound, volume);
            JAVA_NANOS.addAndGet(System.nanoTime() - start);
            compare(javaBuffer, values, volume);
            return javaBuffer;
        }
        ScopedDensityBuffer buffer = context.acquireBuffer(volume);
        for (int i = 0; i < values.length; i++) {
            buffer.set(i, values[i]);
        }
        ACCEPTED.incrementAndGet();
        return buffer;
    }

    private static void compare(ScopedDensityBuffer expected, float[] actual, DensityVolume volume) {
        long checked = SHADOW_CHECKED.incrementAndGet();
        int bad = 0;
        int first = -1;
        for (int i = 0; i < actual.length; i++) {
            if (Float.floatToRawIntBits(expected.get(i)) != Float.floatToRawIntBits(actual[i])) {
                if (first < 0) {
                    first = i;
                }
                bad++;
            }
        }
        if (bad > 0) {
            SHADOW_MISMATCHED.incrementAndGet();
            VALUES_MISMATCHED.addAndGet(bad);
            if (SHADOW_MISMATCHED.get() <= 8) {
                int x = first / volume.sizeY() % volume.sizeX();
                int z = first / volume.sizeY() / volume.sizeX();
                int y = first % volume.sizeY();
                MmsPerf.LOG.warn(
                    "Rust density mismatch at volume ({}, {}, {}) block ({}, {}, {}): java={} rust={}, {} of {} values differ",
                    volume.minBlockX(),
                    volume.minBlockY(),
                    volume.minBlockZ(),
                    volume.blockX(x),
                    volume.blockY(y),
                    volume.blockZ(z),
                    expected.get(first),
                    actual[first],
                    bad,
                    actual.length
                );
            }
        }
        if (checked % 256 == 0) {
            MmsPerf.LOG.info("{}", summary());
        }
    }

    private static void failed(String reason) {
        if (DISABLED.compareAndSet(false, true)) {
            MmsPerf.LOG.warn("Rust density disabled for this session: {}", reason);
        }
    }

    private static int[] volumeInts(DensityVolume volume) {
        return new int[] {
            volume.sizeX(),
            volume.sizeY(),
            volume.sizeZ(),
            volume.minBlockX(),
            volume.minBlockY(),
            volume.minBlockZ(),
            volume.stepBlockX(),
            volume.stepBlockY(),
            volume.stepBlockZ()
        };
    }

    private static long total() {
        return ACCEPTED.get()
            + SHADOW_CHECKED.get()
            + FALLBACK_BLEND.get()
            + FALLBACK_STRUCTURE.get()
            + FALLBACK_UNSUPPORTED.get()
            + FALLBACK_ERROR.get();
    }

    // Sampler types with no native form, with how many routers hit each.
    public static Map<String, Integer> unsupportedTypes() {
        return new TreeMap<>(UNSUPPORTED_TYPES);
    }

    // One line with the counters and average times.
    public static String summary() {
        long nativeSamples = ACCEPTED.get() + SHADOW_CHECKED.get();
        String rust = nativeSamples == 0 ? "n/a" : String.format("%.2fms", RUST_NANOS.get() / 1.0e6 / nativeSamples);
        long shadows = SHADOW_CHECKED.get();
        String java = shadows == 0 ? "n/a" : String.format("%.2fms", JAVA_NANOS.get() / 1.0e6 / shadows);
        return "Rust density accepted=" + ACCEPTED.get()
            + " shadow_checked=" + shadows
            + " shadow_mismatched=" + SHADOW_MISMATCHED.get()
            + " values_mismatched=" + VALUES_MISMATCHED.get()
            + " fallback=(blend=" + FALLBACK_BLEND.get()
            + " structure=" + FALLBACK_STRUCTURE.get()
            + " unsupported=" + FALLBACK_UNSUPPORTED.get()
            + " error=" + FALLBACK_ERROR.get() + ")"
            + " rust_avg=" + rust
            + " java_avg=" + java
            + (DISABLED.get() ? " DISABLED" : "");
    }
}
