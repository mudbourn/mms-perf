package info.mudbourn.mmsperf.mixin.bwg;

import info.mudbourn.mmsperf.compat.BwgBiomeCache;
import info.mudbourn.mmsperf.compat.BwgBiomeSkip;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
    targets = "net.potionstudios.biomeswevegone.world.level.levelgen.customterrain.CragGardenExtension",
    remap = false
)
public abstract class BwgCragGardenExtensionMixin {

    @Inject(method = "runCragGardenExtension", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void mmsperf$begin(
        Function<BlockPos, Holder<Biome>> biomeGetter,
        ChunkAccess chunk,
        long worldSeed,
        @Coerce Object noiseParameters,
        @Coerce Object cliffSpacingParams,
        CallbackInfo ci
    ) {
        if (BwgBiomeSkip.mayContain(chunk, BwgBiomeSkip.CRAG_GARDENS)) {
            BwgBiomeCache.enter();
        } else {
            ci.cancel();
        }
    }

    @Inject(method = "runCragGardenExtension", at = @At("RETURN"), remap = false, require = 0)
    private static void mmsperf$end(
        Function<BlockPos, Holder<Biome>> biomeGetter,
        ChunkAccess chunk,
        long worldSeed,
        @Coerce Object noiseParameters,
        @Coerce Object cliffSpacingParams,
        CallbackInfo ci
    ) {
        BwgBiomeCache.exit(false);
    }
}
