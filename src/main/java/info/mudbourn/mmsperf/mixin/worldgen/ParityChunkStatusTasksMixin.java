package info.mudbourn.mmsperf.mixin.worldgen;

import info.mudbourn.mmsperf.worldgen.parity.Parity;
import info.mudbourn.mmsperf.worldgen.parity.ParityStage;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStatusTasks.class)
public abstract class ParityChunkStatusTasksMixin {

    @Inject(method = "buildTerrain", at = @At("RETURN"), cancellable = true)
    private static void mmsperf$terrain(
        WorldGenContext context,
        ChunkStep step,
        StaticCache2D<GenerationChunkHolder> cache,
        ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        mmsperf$hook(context, ParityStage.TERRAIN, cir);
        mmsperf$hook(context, ParityStage.TERRAIN_HEIGHTMAPS, cir);
    }

    @Inject(method = "light", at = @At("RETURN"), cancellable = true)
    private static void mmsperf$light(
        WorldGenContext context,
        ChunkStep step,
        StaticCache2D<GenerationChunkHolder> cache,
        ChunkAccess chunk,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        mmsperf$hook(context, ParityStage.FEATURES, cir);
    }

    private static void mmsperf$hook(
        WorldGenContext context,
        ParityStage stage,
        CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
    ) {
        if (Parity.active()) {
            cir.setReturnValue(Parity.wrap(cir.getReturnValue(), context.level(), stage));
        }
    }
}
