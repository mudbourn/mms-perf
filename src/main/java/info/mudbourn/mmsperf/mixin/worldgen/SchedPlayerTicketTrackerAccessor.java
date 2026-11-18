package info.mudbourn.mmsperf.mixin.worldgen;

import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
public interface SchedPlayerTicketTrackerAccessor {

    @Accessor("this$0")
    DistanceManager mmsperf$owner();
}
