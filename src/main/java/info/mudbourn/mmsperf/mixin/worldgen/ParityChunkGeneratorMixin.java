package info.mudbourn.mmsperf.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsperf.worldgen.parity.ParityTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
public abstract class ParityChunkGeneratorMixin {

    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"))
    private void mmsperf$traceBegin(
        WorldGenLevel level,
        ChunkAccess chunk,
        StructureManager structures,
        CallbackInfo ci
    ) {
        ParityTrace.begin();
    }

    @WrapOperation(
        method = "applyBiomeDecoration",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/placement/FeaturePlacer;placeWithBiomeCheck(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"
        )
    )
    private boolean mmsperf$traceFeature(
        FeaturePlacer placer,
        PlacedFeature feature,
        RandomSource random,
        BlockPos origin,
        Operation<Boolean> original,
        @Local(argsOnly = true) WorldGenLevel level
    ) {
        boolean placed = original.call(placer, feature, random, origin);
        ParityTrace.feature(level, feature, placed, random);
        return placed;
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void mmsperf$traceEnd(
        WorldGenLevel level,
        ChunkAccess chunk,
        StructureManager structures,
        CallbackInfo ci
    ) {
        ParityTrace.end(level, chunk);
    }
}
