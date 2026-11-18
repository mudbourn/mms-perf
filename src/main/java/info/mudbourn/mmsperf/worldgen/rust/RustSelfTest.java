package info.mudbourn.mmsperf.worldgen.rust;

// Checks the native evaluator against values computed in Java on a tiny program.
final class RustSelfTest {

    private RustSelfTest() {
    }

    static String run() {
        ProgramWriter writer = new ProgramWriter();
        int gradient = writer.addNode(ProgramWriter.GRADIENT, out -> {
            out.writeByte(1);
            out.writeByte(0);
            out.writeInt(0);
            out.writeInt(0);
            out.writeInt(8);
            out.writeFloat(0.25f);
            out.writeFloat(0.125f);
        });
        int scaled = writer.addNode(ProgramWriter.CONST_BINARY, out -> {
            out.writeByte(2);
            out.writeInt(gradient);
            out.writeFloat(2.5f);
        });
        long handle = RustNative.createDensity(writer.finish(scaled));
        if (handle == 0) {
            return "Rust self-test failed: program rejected";
        }
        try {
            float[] values = RustNative.sampleDensity(handle, new int[] {2, 16, 2, 0, -4, 0, 1, 1, 1});
            if (values == null || values.length != 64) {
                return "Rust self-test failed: wrong result size";
            }
            for (int index = 0; index < values.length; index++) {
                int y = -4 + index % 16;
                float expected = (0.25f + (Math.min(Math.max(y, 0), 8) - 0) * 0.125f) * 2.5f;
                if (Float.floatToIntBits(expected) != Float.floatToIntBits(values[index])) {
                    return "Rust self-test failed at " + index + ": " + values[index] + " != " + expected;
                }
            }
            return "Rust self-test passed";
        } finally {
            RustNative.freeDensity(handle);
        }
    }
}
