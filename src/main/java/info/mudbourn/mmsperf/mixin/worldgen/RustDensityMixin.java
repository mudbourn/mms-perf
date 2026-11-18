package info.mudbourn.mmsperf.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import info.mudbourn.mmsperf.worldgen.rust.RustDensity;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class RustDensityMixin {

    @WrapOperation(
        method = "doFill",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;"
                + "sampleVolume(Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)"
                + "Lnet/minecraft/world/level/levelgen/densityfunction/ScopedDensityBuffer;"
        )
    )
    private ScopedDensityBuffer mmsperf$density(
        DensitySampler.Bound bound,
        DensityVolume volume,
        Operation<ScopedDensityBuffer> original
    ) {
        return RustDensity.sample(bound, volume, original);
    }
}
