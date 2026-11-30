package info.mudbourn.mmsperf.bake;

import com.mojang.datafixers.DataFixer;
import info.mudbourn.mmsperf.worldgen.templates.TemplateCache;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.DataFixers;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class TemplateBaker {

    private static final String PREFIX = "data/";
    private static final String MARKER = "/structure/";
    private static final String SUFFIX = ".nbt";

    private static final AtomicInteger SEEN = new AtomicInteger();
    private static final AtomicInteger UPGRADED = new AtomicInteger();
    private static final AtomicInteger CURRENT = new AtomicInteger();
    private static final AtomicInteger FAILED = new AtomicInteger();
    private static final AtomicReference<String> FIRST_ERROR = new AtomicReference<>();

    private TemplateBaker() {
    }

    // Bakes every structure template in a mods folder into an output folder.
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: TemplateBaker <mods folder> <output folder>");
            System.exit(2);
        }
        Path mods = Path.of(args[0]);
        Path out = Path.of(args[1]);
        Files.createDirectories(out);

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        DataFixer fixer = DataFixers.getDataFixer();

        List<Path> archives;
        try (Stream<Path> files = Files.list(mods)) {
            archives = files
                .filter(path -> path.toString().endsWith(".jar") || path.toString().endsWith(".zip"))
                .sorted()
                .toList();
        }

        long start = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());
        for (Path archive : archives) {
            bakeArchive(archive, out, fixer, pool);
        }
        pool.shutdown();

        System.out.println(
            "Total: jars scanned=" + archives.size()
                + " templates seen=" + SEEN.get()
                + " upgraded=" + UPGRADED.get()
                + " already current=" + CURRENT.get()
                + " failed=" + FAILED.get()
                + " elapsed_ms=" + (System.nanoTime() - start) / 1_000_000
        );
        String error = FIRST_ERROR.get();
        if (error != null) {
            System.out.println("First error: " + error);
        }
    }

    private static void bakeArchive(Path archive, Path out, DataFixer fixer, ExecutorService pool) {
        AtomicInteger upgraded = new AtomicInteger();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            List<Future<?>> tasks = new ArrayList<>();
            zip.stream()
                .filter(entry -> isTemplate(entry.getName()))
                .forEach(entry -> tasks.add(pool.submit(() -> bakeEntry(zip, entry, out, fixer, upgraded))));
            for (Future<?> task : tasks) {
                task.get();
            }
        } catch (Exception e) {
            fail(archive.getFileName().toString(), e);
        }
        if (upgraded.get() > 0) {
            System.out.println(archive.getFileName() + ": upgraded " + upgraded.get());
        }
    }

    private static boolean isTemplate(String name) {
        return name.startsWith(PREFIX) && name.endsWith(SUFFIX) && name.indexOf(MARKER, PREFIX.length()) > 0;
    }

    private static void bakeEntry(ZipFile zip, ZipEntry entry, Path out, DataFixer fixer, AtomicInteger upgraded) {
        SEEN.incrementAndGet();
        String name = entry.getName();
        try {
            byte[] bytes;
            try (InputStream stream = zip.getInputStream(entry)) {
                bytes = stream.readAllBytes();
            }
            CompoundTag raw = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
            CompoundTag fixed = TemplateCache.upgrade(fixer, raw).orElse(null);
            if (fixed == null) {
                CURRENT.incrementAndGet();
                return;
            }
            int split = name.indexOf(MARKER, PREFIX.length());
            String id = name.substring(PREFIX.length(), split)
                + ":"
                + name.substring(split + MARKER.length(), name.length() - SUFFIX.length());
            TemplateCache.writeAtomic(out.resolve(TemplateCache.key(id, bytes) + SUFFIX), fixed);
            UPGRADED.incrementAndGet();
            upgraded.incrementAndGet();
        } catch (IOException | RuntimeException e) {
            fail(name, e);
        }
    }

    private static void fail(String what, Exception e) {
        FAILED.incrementAndGet();
        FIRST_ERROR.compareAndSet(null, what + ": " + e);
    }
}
