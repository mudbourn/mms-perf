package info.mudbourn.mmsperf.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import info.mudbourn.mmsperf.worldgen.templates.TemplateIo;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Runs structure template reads on threads nobody interrupts. If a worldgen thread is interrupted
 * mid-read (Distant Horizons does this when a world closes), NIO closes the mod jar's shared zip
 * channel and every later read from that jar fails until restart: templates go missing and the
 * world cannot be reopened.
 */
@Mixin(ResourceManagerTemplateSource.class)
public abstract class TemplateLoadInterruptGuardMixin {

    @WrapMethod(method = "load(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;")
    private Optional<StructureTemplate> mmsperf$loadUninterruptibly(Identifier id, Operation<Optional<StructureTemplate>> original) {
        return TemplateIo.run(() -> original.call(id));
    }
}
