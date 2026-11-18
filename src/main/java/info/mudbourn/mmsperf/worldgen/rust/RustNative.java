package info.mudbourn.mmsperf.worldgen.rust;

import info.mudbourn.mmsperf.MmsPerf;
import info.mudbourn.mmsperf.NativeLibrary;

// Loads the native evaluator when a mode needs it and declares its entry points.
public final class RustNative {

    private static boolean loaded;
    private static String version = "none";
    private static String failure = "not requested";
    private static String selfTest = "not run";

    private RustNative() {
    }

    // Loads the library when the rust noise mode is not off.
    public static void init() {
        if (!MmsPerf.config.rust.anyOn()) {
            MmsPerf.LOG.info("Rust sidecar off");
            return;
        }
        if (!NativeLibrary.load()) {
            failure = NativeLibrary.failure();
            MmsPerf.LOG.warn("Rust sidecar unavailable, using Java for this session: {}", failure);
            return;
        }
        try {
            version = version();
            selfTest = RustSelfTest.run();
            if (selfTest.startsWith("Rust self-test passed")) {
                loaded = true;
                MmsPerf.LOG.info("Rust sidecar loaded version {} in mode {}", version, MmsPerf.config.rust.noiseMode);
            } else {
                failure = "self-test failed";
                MmsPerf.LOG.warn("Rust sidecar disabled, using Java for this session: {}", selfTest);
            }
        } catch (RuntimeException | LinkageError e) {
            failure = e.toString();
            MmsPerf.LOG.warn("Rust sidecar unavailable, using Java for this session: {}", failure);
        }
    }

    public static boolean loaded() {
        return loaded;
    }

    public static String nativeVersion() {
        return version;
    }

    public static String failure() {
        return failure;
    }

    public static String selfTestResult() {
        return selfTest;
    }

    // Returns the crate version.
    public static native String version();

    // Parses a translated program and returns a handle, or 0 when it is malformed.
    public static native long createDensity(byte[] program);

    public static native void freeDensity(long handle);

    // Samples the program root over a volume of nine ints and returns the values, or null on failure.
    public static native float[] sampleDensity(long handle, int[] volume);
}
