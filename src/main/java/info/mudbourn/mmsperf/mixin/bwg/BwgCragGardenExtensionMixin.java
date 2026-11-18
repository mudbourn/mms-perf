package info.mudbourn.mmsperf.mixin.bwg;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsperf.compat.BwgBiomeCache;
import info.mudbourn.mmsperf.compat.BwgBiomeSkip;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(
    targets = "net.potionstudios.biomeswevegone.world.level.levelgen.customterrain.CragGardenExtension",
    remap = false
)
public abstract class BwgCragGardenExtensionMixin {

    @WrapMethod(method = "runCragGardenExtension", remap = false, require = 0)
    private static void mmsperf$scope(
        Function<BlockPos, Holder<Biome>> biomeGetter,
        ChunkAccess chunk,
        long worldSeed,
        Object noiseParameters,
        Object cliffSpacingParams,
        Operation<Void> original
    ) {
        BwgBiomeCache.enter();
        try {
            if (BwgBiomeSkip.mayContain(chunk, BwgBiomeSkip.CRAG_GARDENS)) {
                original.call(biomeGetter, chunk, worldSeed, noiseParameters, cliffSpacingParams);
            }
        } finally {
            BwgBiomeCache.exit(false);
        }
    }
}
