package info.mudbourn.mmsperf.mixin.worldgen;

import com.mojang.datafixers.DataFixer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TemplateSource.class)
public interface TemplateSourceAccessor {

    @Accessor("fixerUpper")
    DataFixer mmsperf$fixer();

    @Invoker("readStructure")
    StructureTemplate mmsperf$readStructure(CompoundTag tag);
}
