package info.mudbourn.mmsperf.worldgen.config;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import info.mudbourn.mmsperf.MmsPerf;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class WorldgenConfig {

    private static final Gson GSON = new GsonBuilder()
        .setPrettyPrinting()
        .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .create();

    private static final String FILE_NAME = "mms_worldgen.json";

    public Scheduling scheduling = new Scheduling();
    public Parity parity = new Parity();
    public Compat compat = new Compat();
    public Rust rust = new Rust();
    public Movement movement = new Movement();
    public Templates templates = new Templates();
    public PreChunk prechunk = new PreChunk();
    public Diagnostics diagnostics = new Diagnostics();
    public Storage storage = new Storage();

    public static final class Scheduling {
        public boolean enabled = false;
        public int playerMaxGenerateRate = 40;
        public int playerMaxConcurrentGenerates = 10;
        public int minConcurrentGenerates = 10;
        public int uncappedGenerateRate = 1000;
        public int uncappedConcurrentGenerates = 128;
        public int capStartPlayers = 15;
        public int capFullPlayers = 25;
        public int playerMaxLoadRate = 120;
        public boolean headingBias = true;
        public double lookaheadSeconds = 8;
        public double prefetchConeDegrees = 35;
        public int maxPrefetchChunks = 1024;
        public double prefetchShare = 0.75;

        private void validate() {
            playerMaxGenerateRate = fix(
                "scheduling.player_max_generate_rate",
                playerMaxGenerateRate,
                1,
                10000
            );
            playerMaxConcurrentGenerates = fix(
                "scheduling.player_max_concurrent_generates",
                playerMaxConcurrentGenerates,
                1,
                1024
            );
            uncappedGenerateRate = fix(
                "scheduling.uncapped_generate_rate",
                uncappedGenerateRate,
                playerMaxGenerateRate,
                10000
            );
            uncappedConcurrentGenerates = fix(
                "scheduling.uncapped_concurrent_generates",
                uncappedConcurrentGenerates,
                playerMaxConcurrentGenerates,
                1024
            );
            minConcurrentGenerates = fix(
                "scheduling.min_concurrent_generates",
                minConcurrentGenerates,
                1,
                uncappedConcurrentGenerates
            );
            capStartPlayers = fix("scheduling.cap_start_players", capStartPlayers, 0, 1000);
            capFullPlayers = fix("scheduling.cap_full_players", capFullPlayers, capStartPlayers + 1, 1001);
            playerMaxLoadRate = fix("scheduling.player_max_load_rate", playerMaxLoadRate, 1, 10000);
            lookaheadSeconds = fix("scheduling.lookahead_seconds", lookaheadSeconds, 0, 60);
            prefetchConeDegrees = fix("scheduling.prefetch_cone_degrees", prefetchConeDegrees, 5, 90);
            maxPrefetchChunks = fix("scheduling.max_prefetch_chunks", maxPrefetchChunks, 0, 4096);
            prefetchShare = fix("scheduling.prefetch_share", prefetchShare, 0, 1);
        }
    }

    public static final class Parity {
        public String mode = "off";
        public String label = "default";

        private void validate() {
            if (!"off".equals(mode) && !"record".equals(mode) && !"check".equals(mode)) {
                MmsPerf.LOG.warn("parity.mode = {} is not off, record or check, using off", mode);
                mode = "off";
            }
            if (label == null || !label.matches("[A-Za-z0-9_.-]+")) {
                MmsPerf.LOG.warn("parity.label = {} is not a plain name, using default", label);
                label = "default";
            }
        }
    }

    public static final class Rust {
        public String noiseMode = "off";

        // Whether any native mode is requested.
        public boolean anyOn() {
            return !"off".equals(noiseMode);
        }

        private void validate() {
            if (!"off".equals(noiseMode) && !"shadow".equals(noiseMode) && !"on".equals(noiseMode)) {
                MmsPerf.LOG.warn("rust.noise_mode = {} is not off, shadow or on, using off", noiseMode);
                noiseMode = "off";
            }
        }
    }

    public static final class Compat {
        public boolean bwgBiomeCache = true;
        public boolean terrablenderLockfree = true;
    }

    public static final class Movement {
        public boolean rejectUnreadyChunks = true;
        public boolean preloadTeleports = true;
    }

    public static final class Diagnostics {
        public int chunkStallMs = 50;

        private void validate() {
            chunkStallMs = fix("diagnostics.chunk_stall_ms", chunkStallMs, 0, 60000);
        }
    }

    public static final class Templates {
        public boolean diskCache = false;
    }

    public static final class Storage {
        public String regionCompression = "vanilla";

        private void validate() {
            if (!"vanilla".equals(regionCompression) && !"deflate".equals(regionCompression) && !"lz4".equals(regionCompression)) {
                MmsPerf.LOG.warn("storage.region_compression = {} is not vanilla, deflate or lz4, using vanilla", regionCompression);
                regionCompression = "vanilla";
            }
        }
    }

    public static final class PreChunk {
        public boolean enabled = true;
        public int margin = 3;

        private void validate() {
            margin = fix("prechunk.margin", margin, 0, 32);
        }
    }

    private static int fix(String field, int value, int min, int max) {
        int fixed = Math.max(min, Math.min(max, value));
        if (fixed != value) {
            MmsPerf.LOG.warn("{} = {} is out of range, using {}", field, value, fixed);
        }
        return fixed;
    }

    private static double fix(String field, double value, double min, double max) {
        double fixed = Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
        if (fixed != value) {
            MmsPerf.LOG.warn("{} = {} is out of range, using {}", field, value, fixed);
        }
        return fixed;
    }

    // Loads config from disk, writing defaults when the file is missing.
    public static WorldgenConfig load() {
        Path path = configPath();
        if (!Files.exists(path)) {
            WorldgenConfig fresh = new WorldgenConfig();
            fresh.save();
            return fresh;
        }

        try {
            WorldgenConfig loaded = GSON.fromJson(Files.readString(path), WorldgenConfig.class);
            if (loaded == null) {
                return new WorldgenConfig();
            }
            loaded.validate();
            return loaded;
        } catch (IOException | RuntimeException e) {
            MmsPerf.LOG.error("Failed to read {}, using defaults", FILE_NAME, e);
            return new WorldgenConfig();
        }
    }

    private void validate() {
        if (scheduling == null) {
            scheduling = new Scheduling();
        }
        if (parity == null) {
            parity = new Parity();
        }
        if (compat == null) {
            compat = new Compat();
        }
        if (rust == null) {
            rust = new Rust();
        }
        if (movement == null) {
            movement = new Movement();
        }
        if (templates == null) {
            templates = new Templates();
        }
        if (prechunk == null) {
            prechunk = new PreChunk();
        }
        if (diagnostics == null) {
            diagnostics = new Diagnostics();
        }
        if (storage == null) {
            storage = new Storage();
        }
        scheduling.validate();
        parity.validate();
        rust.validate();
        prechunk.validate();
        diagnostics.validate();
        storage.validate();
    }

    private void save() {
        try {
            Files.writeString(configPath(), GSON.toJson(this));
        } catch (IOException e) {
            MmsPerf.LOG.error("Failed to write {}", FILE_NAME, e);
        }
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }
}
