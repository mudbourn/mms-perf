package info.mudbourn.mmsperf.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// Loads a missing structure template outside the template map's lock, sharing one load between threads asking for the same template.
@Mixin(StructureTemplateManager.class)
public abstract class TemplateLoadUnlockedMixin {

    @Unique
    private final Map<Object, CompletableFuture<Object>> mmsperf$loading = new ConcurrentHashMap<>();

    @WrapOperation(
        method = "get(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;",
        at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;")
    )
    private Object mmsperf$loadUnlocked(Map<Object, Object> templates, Object id, Function<Object, Object> load, Operation<Object> original) {
        Object cached = templates.get(id);
        if (cached != null) {
            return cached;
        }
        CompletableFuture<Object> mine = new CompletableFuture<>();
        CompletableFuture<Object> running = mmsperf$loading.putIfAbsent(id, mine);
        if (running != null) {
            return mmsperf$await(running);
        }
        try {
            Object template = templates.get(id);
            if (template == null) {
                template = load.apply(id);
                Object raced = template == null ? null : templates.putIfAbsent(id, template);
                if (raced != null) {
                    template = raced;
                }
            }
            mine.complete(template);
            return template;
        } catch (Throwable t) {
            mine.completeExceptionally(t);
            throw t;
        } finally {
            mmsperf$loading.remove(id, mine);
        }
    }

    // The result of another thread's load of the same template, rethrowing what it threw.
    @Unique
    private static Object mmsperf$await(CompletableFuture<Object> running) {
        try {
            return running.join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            if (e.getCause() instanceof Error err) {
                throw err;
            }
            throw e;
        }
    }
}
