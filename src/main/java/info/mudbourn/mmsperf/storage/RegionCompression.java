package info.mudbourn.mmsperf.storage;

import info.mudbourn.mmsperf.MmsPerf;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

// Applies storage.region_compression on integrated servers.
public final class RegionCompression {

    private RegionCompression() {
    }

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            String mode = MmsPerf.config.storage.regionCompression;
            if (server.isDedicatedServer() || "vanilla".equals(mode)) {
                return;
            }
            RegionFileVersion.configure(mode);
            MmsPerf.LOG.info("Region compression set to {}", mode);
        });
    }
}
