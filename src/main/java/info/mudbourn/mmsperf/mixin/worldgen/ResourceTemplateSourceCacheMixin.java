package info.mudbourn.mmsperf.mixin.worldgen;

import info.mudbourn.mmsperf.MmsPerf;
import info.mudbourn.mmsperf.worldgen.templates.TemplateCache;
import java.util.Optional;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourceManagerTemplateSource.class)
public abstract class ResourceTemplateSourceCacheMixin {

    @Shadow
    private ResourceManager resourceManager;

    @Shadow
    @Final
    private FileToIdConverter fileToIdConverter;

    @Inject(method = "load(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true)
    private void mmsperf$diskCache(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> cir) {
        if (!MmsPerf.config.templates.diskCache) {
            return;
        }
        TemplateSourceAccessor source = (TemplateSourceAccessor) this;
        Optional<StructureTemplate> template = TemplateCache.load(
            resourceManager,
            fileToIdConverter.idToFile(id),
            id,
            source.mmsperf$fixer(),
            source::mmsperf$readStructure
        );
        if (template.isPresent()) {
            cir.setReturnValue(template);
        }
    }
}
