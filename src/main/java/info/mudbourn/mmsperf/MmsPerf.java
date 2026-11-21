package info.mudbourn.mmsperf;

import info.mudbourn.mmsperf.storage.RegionCompression;
import info.mudbourn.mmsperf.worldgen.command.WorldgenCommand;
import info.mudbourn.mmsperf.worldgen.config.WorldgenConfig;
import info.mudbourn.mmsperf.worldgen.move.TeleportPreload;
import info.mudbourn.mmsperf.worldgen.parity.Parity;
import info.mudbourn.mmsperf.worldgen.prechunk.PreChunk;
import info.mudbourn.mmsperf.worldgen.rust.RustDensity;
import info.mudbourn.mmsperf.worldgen.rust.RustNative;
import info.mudbourn.mmsperf.worldgen.sched.Sched;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MmsPerf implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("mms_perf");
    public static WorldgenConfig config;

    @Override
    public void onInitialize() {
        config = WorldgenConfig.load();
        CommandRegistrationCallback.EVENT.register(
            (dispatcher, registryAccess, environment) -> WorldgenCommand.register(dispatcher)
        );
        RustNative.init();
        RustDensity.init();
        Parity.init();
        Sched.init();
        PreChunk.init();
        TeleportPreload.init();
        RegionCompression.init();
        LOG.info("MMS Perf loaded.");
    }
}
