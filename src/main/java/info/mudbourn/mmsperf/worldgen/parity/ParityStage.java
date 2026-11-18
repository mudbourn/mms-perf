package info.mudbourn.mmsperf.worldgen.parity;

public enum ParityStage {
    TERRAIN("terrain", true),
    TERRAIN_HEIGHTMAPS("terrain_heightmaps", true),
    FEATURES("features", false),
    FEATURE_TRACE("feature_trace", false);

    public final String id;
    // Whether a mismatch fails the check rather than only being counted.
    public final boolean gated;

    ParityStage(String id, boolean gated) {
        this.id = id;
        this.gated = gated;
    }
}
