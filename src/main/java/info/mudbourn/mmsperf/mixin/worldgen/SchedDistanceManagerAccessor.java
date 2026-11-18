package info.mudbourn.mmsperf.mixin.worldgen;

import java.util.concurrent.Executor;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DistanceManager.class)
public interface SchedDistanceManagerAccessor {

    @Accessor("ticketStorage")
    TicketStorage mmsperf$ticketStorage();

    @Accessor("mainThreadExecutor")
    Executor mmsperf$mainThreadExecutor();
}
