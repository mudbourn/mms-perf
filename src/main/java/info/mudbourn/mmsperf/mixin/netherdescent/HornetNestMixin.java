package info.mudbourn.mmsperf.mixin.netherdescent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.potionstudios.netherdescent.world.entity.animal.Hornet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// A hornet heading home read its nest block even when the nest's chunk was unloaded, so the server thread waited
// on that chunk. While the chunk is not loaded the hornet does not enter, and tries again on a later tick.
@Mixin(Hornet.class)
abstract class HornetNestMixin {

    @Shadow
    private BlockPos nestPos;

    @Inject(method = "tryEnterNest", at = @At("HEAD"), cancellable = true)
    private void mmsPerf$skipUnloadedNest(ServerLevel level, CallbackInfoReturnable<Boolean> cir) {
        BlockPos nest = this.nestPos;
        if (nest != null && level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(nest.getX()), SectionPos.blockToSectionCoord(nest.getZ())) == null) {
            cir.setReturnValue(false);
        }
    }
}
