package info.mudbourn.mmsperf.worldgen.rust;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

// Collects the tables of a translated density network and serializes them for the native parser.
public final class ProgramWriter {

    public static final int CONST = 0;
    public static final int GRADIENT = 1;
    public static final int DISTANCE = 2;
    public static final int END_ISLANDS = 3;
    public static final int NOISE = 4;
    public static final int SHIFTED_XZ = 5;
    public static final int SHIFTED_XYZ = 6;
    public static final int SHIFT_B = 7;
    public static final int BINARY = 8;
    public static final int CONST_BINARY = 9;
    public static final int UNARY = 10;
    public static final int ROUND = 11;
    public static final int POW_CONST_BASE = 12;
    public static final int POW_CONST_EXPONENT = 13;
    public static final int POW = 14;
    public static final int LERP = 15;
    public static final int CLAMP = 16;
    public static final int RANGE_CHOICE = 17;
    public static final int SELECT = 18;
    public static final int SPLINE = 19;
    public static final int FIND_TOP_SURFACE = 20;
    public static final int INTERPOLATED = 21;
    public static final int SLICE_X = 22;
    public static final int SLICE_Y = 23;
    public static final int SLICE_Z = 24;
    public static final int SLICE_XZ = 25;
    public static final int CACHE = 26;

    private final List<byte[]> stacks = new ArrayList<>();
    private final List<byte[]> simplexes = new ArrayList<>();
    private final List<byte[]> splines = new ArrayList<>();
    private final List<byte[]> nodes = new ArrayList<>();

    // Writes one record through the given body and returns its bytes.
    public interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    public static byte[] record(Body body) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            body.write(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    public int addStack(byte[] stack) {
        stacks.add(stack);
        return stacks.size() - 1;
    }

    public int addSimplex(byte[] simplex) {
        simplexes.add(simplex);
        return simplexes.size() - 1;
    }

    public int addSpline(byte[] spline) {
        splines.add(spline);
        return splines.size() - 1;
    }

    public int addNode(int op, Body body) {
        nodes.add(record(out -> {
            out.writeByte(op);
            body.write(out);
        }));
        return nodes.size() - 1;
    }

    public int nodeCount() {
        return nodes.size();
    }

    public int stackCount() {
        return stacks.size();
    }

    // Produces the final program bytes with the given root node.
    public byte[] finish(int root) {
        return record(out -> {
            out.writeBytes("DEN1");
            for (List<byte[]> table : List.of(stacks, simplexes, splines, nodes)) {
                out.writeInt(table.size());
                for (byte[] entry : table) {
                    out.write(entry);
                }
            }
            out.writeInt(root);
        });
    }
}
