package info.mudbourn.mmsperf.mixin.bwg;

import info.mudbourn.mmsperf.compat.BwgBiomeCache;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BiomeManager.class)
public abstract class BwgBiomeManagerMixin {

    @ModifyVariable(
        method = "withDifferentSource",
        at = @At("HEAD"),
        argsOnly = true,
        require = 0
    )
    private BiomeResolver mmsperf$cachedSource(BiomeResolver source) {
        return BwgBiomeCache.wrap(source);
    }
}
