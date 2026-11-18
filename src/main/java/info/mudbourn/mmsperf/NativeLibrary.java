package info.mudbourn.mmsperf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

// Loads the bundled native library once for every feature that uses it.
public final class NativeLibrary {

    private static boolean attempted;
    private static boolean loaded;
    private static String failure = "not requested";

    private NativeLibrary() {
    }

    // Loads the library on first call and returns whether it is usable.
    public static synchronized boolean load() {
        if (attempted) {
            return loaded;
        }
        attempted = true;
        try {
            String resource = resourcePath();
            Path file = extract(resource);
            System.load(file.toAbsolutePath().toString());
            loaded = true;
            MmsPerf.LOG.info("Loaded native {}", resource);
        } catch (IOException | RuntimeException | LinkageError e) {
            failure = e.toString();
            MmsPerf.LOG.warn("Native library unavailable, native features use their Java fallback or stay off: {}", failure);
        }
        return loaded;
    }

    // Why the library is not loaded, for status output.
    public static synchronized String failure() {
        return failure;
    }

    private static String resourcePath() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
        String cpu;
        if (arch.equals("aarch64") || arch.equals("arm64")) {
            cpu = "aarch64";
        } else if (arch.equals("amd64") || arch.equals("x86_64")) {
            cpu = "x86_64";
        } else {
            throw new UnsupportedOperationException("no native library for " + os + " " + arch);
        }
        if (os.contains("mac")) {
            return "/natives/macos-" + cpu + "/libmms_perf_native.dylib";
        }
        if (os.contains("linux")) {
            return "/natives/linux-" + cpu + "/libmms_perf_native.so";
        }
        if (os.contains("windows") && cpu.equals("x86_64")) {
            return "/natives/windows-x86_64/mms_perf_native.dll";
        }
        throw new UnsupportedOperationException("no native library for " + os + " " + arch);
    }

    private static Path extract(String resource) throws IOException {
        try (InputStream in = NativeLibrary.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("missing " + resource + " in jar");
            }
            String name = resource.substring(resource.lastIndexOf('/') + 1);
            Path dir = Files.createTempDirectory("mms_perf_native");
            Path file = dir.resolve(name);
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            file.toFile().deleteOnExit();
            dir.toFile().deleteOnExit();
            return file;
        }
    }
}
