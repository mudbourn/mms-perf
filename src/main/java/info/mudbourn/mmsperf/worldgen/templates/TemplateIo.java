package info.mudbourn.mmsperf.worldgen.templates;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Runs jar reads on daemon threads that are never interrupted, so NIO never closes a shared zip channel. */
public final class TemplateIo {

    private static final ThreadLocal<Boolean> ON_IO = ThreadLocal.withInitial(() -> false);
    private static final AtomicInteger COUNT = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(() -> {
            ON_IO.set(true);
            r.run();
        }, "mms-template-io-" + COUNT.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    private TemplateIo() {}

    public static <T> T run(Supplier<T> task) {
        if (ON_IO.get()) return task.get();
        CompletableFuture<T> future = CompletableFuture.supplyAsync(task, POOL);
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return future.get();
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof RuntimeException re) throw re;
                    if (cause instanceof Error err) throw err;
                    throw new RuntimeException(cause);
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }
}
