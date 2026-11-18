package info.mudbourn.mmsperf.worldgen.router;

import info.mudbourn.mmsperf.worldgen.rust.DensityTranslator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

public final class RouterDump {
    public record Field(String name, Function<NoiseRouter, DensityFunction> getter) {
    }

    public static final List<Field> FIELDS = List.of(
        new Field("temperature", NoiseRouter::temperature),
        new Field("vegetation", NoiseRouter::vegetation),
        new Field("continents", NoiseRouter::continents),
        new Field("erosion", NoiseRouter::erosion),
        new Field("depth", NoiseRouter::depth),
        new Field("ridges", NoiseRouter::ridges),
        new Field("chunk_surface_level", NoiseRouter::chunkSurfaceLevel),
        new Field("final_density", NoiseRouter::finalDensity)
    );

    private RouterDump() {
    }

    // Writes the compiled sampler inventory of each router field of a level and returns the file.
    public static Path write(ServerLevel level) throws IOException {
        String dimension = level.dimension().identifier().toString();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        List<String> lines = new ArrayList<>();
        lines.add("dimension " + dimension);
        lines.add("generator " + generator.getClass().getName());
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            RandomState randomState = level.getChunkSource().randomState();
            NoiseRouter router = noise.generatorSettings().value().noiseRouter();
            for (Field field : FIELDS) {
                Map<String, Integer> types = DensityTranslator.inventory(randomState.getSampler(field.getter().apply(router)));
                lines.add("field " + field.name() + " types=" + types.size());
                types.forEach((type, count) -> lines.add("field " + field.name() + " type " + count + " " + type));
            }
        }
        Path dir = FabricLoader.getInstance().getGameDir().resolve("mms_router");
        Files.createDirectories(dir);
        Path file = dir.resolve(dimension.replace(':', '_') + ".txt");
        Files.write(file, lines);
        return file;
    }
}
