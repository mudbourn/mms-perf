package info.mudbourn.mmsperf.worldgen.rust;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

// Translates a compiled density sampler tree into the program the native evaluator reads.
public final class DensityTranslator {

    private static final String PACKAGE = "net.minecraft.world.level.levelgen.";
    private static final String GEN = PACKAGE + "densityfunction.generator.";
    private static final String OP = PACKAGE + "densityfunction.op.";
    private static final String SYNTH = PACKAGE + "synth.";

    // The finished program and a count of nodes by sampler type.
    public record Translation(byte[] program, int nodes, int stacks, Map<String, Integer> types) {
    }

    // Raised when a sampler type has no native counterpart.
    public static final class UnsupportedException extends Exception {
        public UnsupportedException(String message) {
            super(message);
        }
    }

    private final ProgramWriter writer = new ProgramWriter();
    private final IdentityHashMap<Object, Integer> nodeIds = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Integer> stackIds = new IdentityHashMap<>();
    private final IdentityHashMap<Object, Integer> simplexIds = new IdentityHashMap<>();
    private final Map<String, Integer> types = new TreeMap<>();

    private DensityTranslator() {
    }

    // Translates a sampler, or throws when any type in it is unknown.
    public static Translation translate(DensitySampler root) throws UnsupportedException {
        DensityTranslator translator = new DensityTranslator();
        try {
            int rootId = translator.visit(root);
            return new Translation(
                translator.writer.finish(rootId),
                translator.writer.nodeCount(),
                translator.writer.stackCount(),
                translator.types
            );
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new UnsupportedException(root.getClass().getName() + " unreadable: " + e);
        }
    }

    // Counts the sampler types of a tree without building a program, listing the unknown ones.
    public static Map<String, Integer> inventory(DensitySampler root) {
        Map<String, Integer> counts = new TreeMap<>();
        try {
            DensityTranslator translator = new DensityTranslator();
            translator.visit(root);
            counts.putAll(translator.types);
        } catch (UnsupportedException e) {
            counts.put("UNSUPPORTED " + e.getMessage(), 1);
        } catch (ReflectiveOperationException | RuntimeException e) {
            counts.put("UNREADABLE " + e, 1);
        }
        return counts;
    }

    private int visit(Object sampler) throws UnsupportedException, ReflectiveOperationException {
        Integer known = nodeIds.get(sampler);
        if (known != null) {
            return known;
        }
        int id = build(sampler);
        nodeIds.put(sampler, id);
        return id;
    }

    private int emit(String type, int op, ProgramWriter.Body body) {
        types.merge(type, 1, Integer::sum);
        return writer.addNode(op, body);
    }

    private int build(Object s) throws UnsupportedException, ReflectiveOperationException {
        String name = s.getClass().getName();
        String type = name.substring(name.lastIndexOf('.') + 1);
        switch (name) {
            case GEN + "ConstantFunction$Sampler":
                return emit(type, ProgramWriter.CONST, out -> out.writeFloat(f(s, "value")));
            case GEN + "GradientFunction$ClampedSampler":
                return gradient(type, s, 0, i(s, "minCoordinate"), i(s, "maxCoordinate"));
            case GEN + "GradientFunction$RepeatSampler":
                return gradient(type, s, 1, i(s, "coordinateRange"), 0);
            case GEN + "GradientFunction$MirroredRepeatSampler":
                return gradient(type, s, 2, i(s, "coordinateRange"), 0);
            case GEN + "DistanceToPointFunction$Sampler":
                return emit(type, ProgramWriter.DISTANCE, out -> {
                    out.writeInt(i(s, "x"));
                    out.writeInt(i(s, "y"));
                    out.writeInt(i(s, "z"));
                    out.writeByte(((Enum<?>) get(s, "metric")).ordinal());
                });
            case GEN + "EndIslandFunction$Sampler": {
                int simplex = simplex(get(s, "islandNoise"));
                return emit(type, ProgramWriter.END_ISLANDS, out -> out.writeInt(simplex));
            }
            case GEN + "NoiseFunction$Sampler": {
                int stack = stack(get(s, "noise"));
                return emit(type, ProgramWriter.NOISE, out -> {
                    out.writeInt(stack);
                    out.writeDouble(d(s, "xzScale"));
                    out.writeDouble(d(s, "yScale"));
                });
            }
            case GEN + "NoiseFunction$ShiftedXzSampler": {
                int shiftX = visit(get(s, "shiftX"));
                int shiftZ = visit(get(s, "shiftZ"));
                int stack = stack(get(s, "noise"));
                return emit(type, ProgramWriter.SHIFTED_XZ, out -> {
                    out.writeInt(shiftX);
                    out.writeInt(shiftZ);
                    out.writeInt(stack);
                    out.writeDouble(d(s, "xzScale"));
                    out.writeDouble(d(s, "yScale"));
                });
            }
            case GEN + "NoiseFunction$ShiftedXyzSampler": {
                int shiftX = visit(get(s, "shiftX"));
                int shiftY = visit(get(s, "shiftY"));
                int shiftZ = visit(get(s, "shiftZ"));
                int stack = stack(get(s, "noise"));
                return emit(type, ProgramWriter.SHIFTED_XYZ, out -> {
                    out.writeInt(shiftX);
                    out.writeInt(shiftY);
                    out.writeInt(shiftZ);
                    out.writeInt(stack);
                    out.writeDouble(d(s, "xzScale"));
                    out.writeDouble(d(s, "yScale"));
                });
            }
            case GEN + "ShiftNoiseFunction$ShiftB$1": {
                int stack = stack(get(s, "val$noise"));
                return emit(type, ProgramWriter.SHIFT_B, out -> out.writeInt(stack));
            }
            case OP + "BinaryFunction$AddSampler":
                return binary(type, s, 0, 0.0f);
            case OP + "BinaryFunction$SubSampler":
                return binary(type, s, 1, 0.0f);
            case OP + "BinaryFunction$MulSampler":
                return binary(type, s, 2, 0.0f);
            case OP + "BinaryFunction$DivSampler":
                return binary(type, s, 3, 0.0f);
            case OP + "BinaryFunction$MinSampler":
                return binary(type, s, 4, f(s, "rightMinValue"));
            case OP + "BinaryFunction$MaxSampler":
                return binary(type, s, 5, f(s, "rightMaxValue"));
            case OP + "BinaryFunction$ConstAddSampler":
                return constBinary(type, 0, visit(get(s, "left")), f(s, "right"));
            case OP + "BinaryFunction$ConstSubSampler":
                return constBinary(type, 1, visit(get(s, "right")), f(s, "left"));
            case OP + "BinaryFunction$ConstMulSampler":
                return constBinary(type, 2, visit(get(s, "left")), f(s, "right"));
            case OP + "BinaryFunction$ConstDivSampler":
                return constBinary(type, 3, visit(get(s, "right")), f(s, "left"));
            case OP + "BinaryFunction$ConstMinSampler":
                return constBinary(type, 4, visit(get(s, "left")), f(s, "right"));
            case OP + "BinaryFunction$ConstMaxSampler":
                return constBinary(type, 5, visit(get(s, "left")), f(s, "right"));
            case OP + "UnaryFunction$AbsSampler":
                return unary(type, s, 0, 0.0f);
            case OP + "UnaryFunction$SquareSampler":
                return unary(type, s, 1, 0.0f);
            case OP + "UnaryFunction$CubeSampler":
                return unary(type, s, 2, 0.0f);
            case OP + "UnaryFunction$SqrtSampler":
                return unary(type, s, 3, 0.0f);
            case OP + "UnaryFunction$LeakyReLUSampler":
                return unary(type, s, 4, f(s, "negativeFactor"));
            case OP + "UnaryFunction$LogSampler":
                return unary(type, s, 5, 0.0f);
            case OP + "UnaryFunction$NegateSampler":
                return unary(type, s, 6, 0.0f);
            case OP + "UnaryFunction$ReciprocalSampler":
                return unary(type, s, 7, 0.0f);
            case OP + "UnaryFunction$SignSampler":
                return unary(type, s, 8, 0.0f);
            case OP + "UnaryFunction$SqueezeSampler":
                return unary(type, s, 9, 0.0f);
            case OP + "RoundFunction$IntegerMultipleSampler": {
                int input = visit(get(s, "input"));
                int kind = ((Enum<?>) get(s, "type")).ordinal();
                return emit(type, ProgramWriter.ROUND, out -> {
                    out.writeByte(kind);
                    out.writeInt(input);
                    out.writeByte(0);
                });
            }
            case OP + "RoundFunction$Sampler": {
                int input = visit(get(s, "input"));
                int multiple = visit(get(s, "multiple"));
                int kind = ((Enum<?>) get(s, "type")).ordinal();
                return emit(type, ProgramWriter.ROUND, out -> {
                    out.writeByte(kind);
                    out.writeInt(input);
                    out.writeByte(1);
                    out.writeInt(multiple);
                });
            }
            case OP + "PowFunction$ConstBaseSampler": {
                int exponent = visit(get(s, "exponent"));
                return emit(type, ProgramWriter.POW_CONST_BASE, out -> {
                    out.writeDouble(d(s, "base"));
                    out.writeInt(exponent);
                });
            }
            case OP + "PowFunction$ConstExponentSampler": {
                int base = visit(get(s, "base"));
                return emit(type, ProgramWriter.POW_CONST_EXPONENT, out -> {
                    out.writeInt(base);
                    out.writeDouble(d(s, "exponent"));
                });
            }
            case OP + "PowFunction$Sampler": {
                int base = visit(get(s, "base"));
                int exponent = visit(get(s, "exponent"));
                return emit(type, ProgramWriter.POW, out -> {
                    out.writeInt(base);
                    out.writeInt(exponent);
                });
            }
            case OP + "LerpFunction$ConstFirstSampler": {
                int alpha = visit(get(s, "alpha"));
                int second = visit(get(s, "second"));
                return emit(type, ProgramWriter.LERP, out -> {
                    out.writeInt(alpha);
                    out.writeByte(1);
                    out.writeFloat(f(s, "first"));
                    out.writeByte(0);
                    out.writeInt(second);
                });
            }
            case OP + "LerpFunction$ConstSecondSampler": {
                int alpha = visit(get(s, "alpha"));
                int first = visit(get(s, "first"));
                return emit(type, ProgramWriter.LERP, out -> {
                    out.writeInt(alpha);
                    out.writeByte(0);
                    out.writeInt(first);
                    out.writeByte(1);
                    out.writeFloat(f(s, "second"));
                });
            }
            case OP + "LerpFunction$Sampler": {
                int alpha = visit(get(s, "alpha"));
                int first = visit(get(s, "first"));
                int second = visit(get(s, "second"));
                return emit(type, ProgramWriter.LERP, out -> {
                    out.writeInt(alpha);
                    out.writeByte(0);
                    out.writeInt(first);
                    out.writeByte(0);
                    out.writeInt(second);
                });
            }
            case OP + "ClampFunction$Sampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.CLAMP, out -> {
                    out.writeInt(input);
                    out.writeFloat(f(s, "min"));
                    out.writeFloat(f(s, "max"));
                });
            }
            case OP + "RangeChoiceFunction$ConstSampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.RANGE_CHOICE, out -> {
                    out.writeInt(input);
                    out.writeFloat(f(s, "minInclusive"));
                    out.writeFloat(f(s, "maxExclusive"));
                    out.writeByte(1);
                    out.writeFloat(f(s, "whenInRange"));
                    out.writeByte(1);
                    out.writeFloat(f(s, "whenOutOfRange"));
                });
            }
            case OP + "RangeChoiceFunction$Sampler": {
                int input = visit(get(s, "input"));
                int inRange = visit(get(s, "whenInRange"));
                int outRange = visit(get(s, "whenOutOfRange"));
                return emit(type, ProgramWriter.RANGE_CHOICE, out -> {
                    out.writeInt(input);
                    out.writeFloat(f(s, "minInclusive"));
                    out.writeFloat(f(s, "maxExclusive"));
                    out.writeByte(0);
                    out.writeInt(inRange);
                    out.writeByte(0);
                    out.writeInt(outRange);
                });
            }
            case OP + "IntervalSelectFunction$Sampler": {
                int input = visit(get(s, "input"));
                float[] thresholds = (float[]) get(s, "thresholds");
                Object[] samplers = (Object[]) get(s, "samplers");
                int[] children = new int[samplers.length];
                for (int k = 0; k < samplers.length; k++) {
                    children[k] = visit(samplers[k]);
                }
                return select(type, input, thresholds, children);
            }
            case OP + "IntervalSelectFunction$SingleThresholdSampler": {
                int input = visit(get(s, "input"));
                int below = visit(get(s, "ifBelow"));
                int above = visit(get(s, "ifAbove"));
                return select(type, input, new float[] {f(s, "threshold")}, new int[] {below, above});
            }
            case OP + "SplineFunction$Sampler":
                return spline(type, s);
            case OP + "FindTopSurfaceFunction$Sampler": {
                int density = visit(get(s, "density"));
                int upper = visit(get(s, "upperBound"));
                return emit(type, ProgramWriter.FIND_TOP_SURFACE, out -> {
                    out.writeInt(density);
                    out.writeInt(upper);
                    out.writeInt(i(s, "lowerBound"));
                    out.writeInt(i(s, "cellHeight"));
                });
            }
            case OP + "InterpolatedFunction$Sampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.INTERPOLATED, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "cellSizeXz"));
                    out.writeInt(i(s, "cellSizeY"));
                });
            }
            case OP + "SliceFunction$XSampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.SLICE_X, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "x"));
                });
            }
            case OP + "SliceFunction$YSampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.SLICE_Y, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "y"));
                });
            }
            case OP + "SliceFunction$ZSampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.SLICE_Z, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "z"));
                });
            }
            case OP + "SliceFunction$XzSampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.SLICE_XZ, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "x"));
                    out.writeInt(i(s, "z"));
                });
            }
            case PACKAGE + "densityfunction.CachingDensitySampler": {
                int input = visit(get(s, "input"));
                return emit(type, ProgramWriter.CACHE, out -> {
                    out.writeInt(input);
                    out.writeInt(i(s, "id"));
                });
            }
            case OP + "BlendDensityFunction$Sampler":
                types.merge(type, 1, Integer::sum);
                return visit(get(s, "input"));
            case PACKAGE + "densityfunction.ContextBoundSampler":
                return contextBound(type, s);
            default:
                throw new UnsupportedException(name);
        }
    }

    // Context fields resolve to their fallbacks, which the runtime guards by requiring an empty blender and beardifier.
    private int contextBound(String type, Object s) throws UnsupportedException, ReflectiveOperationException {
        Object key = get(s, "key");
        if (key != Blender.ALPHA_KEY && key != Blender.OFFSET_KEY && key != Beardifier.CONTEXT_KEY) {
            throw new UnsupportedException("ContextBoundSampler with key " + key);
        }
        types.merge(type, 1, Integer::sum);
        return visit(get(s, "fallbackSampler"));
    }

    private int gradient(String type, Object s, int tiling, int lo, int hi) {
        return emit(type, ProgramWriter.GRADIENT, out -> {
            out.writeByte(((Direction.Axis) get(s, "axis")).ordinal());
            out.writeByte(tiling);
            out.writeInt(i(s, "fromCoordinate"));
            out.writeInt(lo);
            out.writeInt(hi);
            out.writeFloat(f(s, "fromValue"));
            out.writeFloat(f(s, "coordinateFactor"));
        });
    }

    private int binary(String type, Object s, int kind, float bound) throws UnsupportedException, ReflectiveOperationException {
        int left = visit(get(s, "left"));
        int right = visit(get(s, "right"));
        return emit(type, ProgramWriter.BINARY, out -> {
            out.writeByte(kind);
            out.writeInt(left);
            out.writeInt(right);
            out.writeFloat(bound);
        });
    }

    private int constBinary(String type, int kind, int input, float constant) {
        return emit(type, ProgramWriter.CONST_BINARY, out -> {
            out.writeByte(kind);
            out.writeInt(input);
            out.writeFloat(constant);
        });
    }

    private int unary(String type, Object s, int kind, float factor) throws UnsupportedException, ReflectiveOperationException {
        int input = visit(get(s, "input"));
        return emit(type, ProgramWriter.UNARY, out -> {
            out.writeByte(kind);
            out.writeInt(input);
            out.writeFloat(factor);
        });
    }

    private int select(String type, int input, float[] thresholds, int[] children) {
        return emit(type, ProgramWriter.SELECT, out -> {
            out.writeInt(input);
            out.writeInt(thresholds.length);
            for (float threshold : thresholds) {
                out.writeFloat(threshold);
            }
            out.writeInt(children.length);
            for (int child : children) {
                out.writeInt(child);
            }
        });
    }

    private int spline(String type, Object s) throws UnsupportedException, ReflectiveOperationException {
        int count = i(s, "coordinateCount");
        int[] coords = new int[count];
        int root = splineTree(get(s, "sampler"), coords);
        return emit(type, ProgramWriter.SPLINE, out -> {
            out.writeInt(root);
            out.writeInt(count);
            for (int coord : coords) {
                out.writeInt(coord);
            }
        });
    }

    // Walks the sampler-form spline a SplineFunction compiled to and returns its table index.
    private int splineTree(Object function, int[] coords) throws UnsupportedException, ReflectiveOperationException {
        Object multipoint = function;
        if (function.getClass().getName().contains("BoundedFloatFunction")) {
            Field constant = findField(function.getClass(), "val$value");
            if (constant != null) {
                float value = (float) constant.get(function);
                return writer.addSpline(ProgramWriter.record(out -> {
                    out.writeByte(0);
                    out.writeFloat(value);
                }));
            }
            multipoint = findField(function.getClass(), "val$multipoint").get(function);
        }
        String name = multipoint.getClass().getName();
        if (name.endsWith("CubicSpline$Constant")) {
            float value = f(multipoint, "value");
            return writer.addSpline(ProgramWriter.record(out -> {
                out.writeByte(0);
                out.writeFloat(value);
            }));
        }
        if (!name.endsWith("CubicSpline$Multipoint")) {
            throw new UnsupportedException("spline form " + name);
        }
        Object coordinate = get(multipoint, "coordinate");
        int index = i(coordinate, "index");
        coords[index] = visit(get(coordinate, "sampler"));
        float[] locations = (float[]) get(multipoint, "locations");
        float[] derivatives = (float[]) get(multipoint, "derivatives");
        List<?> values = (List<?>) get(multipoint, "values");
        int[] children = new int[values.size()];
        for (int k = 0; k < children.length; k++) {
            children[k] = splineTree(values.get(k), coords);
        }
        return writer.addSpline(ProgramWriter.record(out -> {
            out.writeByte(1);
            out.writeInt(index);
            out.writeInt(locations.length);
            for (float location : locations) {
                out.writeFloat(location);
            }
            for (float derivative : derivatives) {
                out.writeFloat(derivative);
            }
            for (int child : children) {
                out.writeInt(child);
            }
        }));
    }

    private int stack(Object noise) throws UnsupportedException, ReflectiveOperationException {
        Integer known = stackIds.get(noise);
        if (known != null) {
            return known;
        }
        if (!noise.getClass().getName().startsWith(SYNTH + "NoiseStack")) {
            throw new UnsupportedException("noise " + noise.getClass().getName());
        }
        Object[] layers = (Object[]) findField(noise.getClass(), "layers").get(noise);
        byte[][] encoded = new byte[layers.length][];
        for (int k = 0; k < layers.length; k++) {
            Object layer = layers[k];
            Object perlin = get(layer, "noise");
            String name = perlin.getClass().getName();
            boolean smeared = name.equals(SYNTH + "SmearedPerlinNoise");
            if (!smeared && !name.equals(SYNTH + "PerlinNoise")) {
                throw new UnsupportedException("noise layer " + name);
            }
            double fudge = smeared ? d(perlin, "fudgeYScale") : 0.0;
            double frequency = d(layer, "frequency");
            float amplitude = f(layer, "amplitude");
            encoded[k] = ProgramWriter.record(out -> {
                out.writeByte(smeared ? 1 : 0);
                out.writeDouble(frequency);
                out.writeFloat(amplitude);
                out.writeDouble(fudge);
                writeGradient(out, perlin);
            });
        }
        int id = writer.addStack(ProgramWriter.record(out -> {
            out.writeInt(encoded.length);
            for (byte[] layer : encoded) {
                out.write(layer);
            }
        }));
        stackIds.put(noise, id);
        return id;
    }

    private int simplex(Object noise) throws UnsupportedException, ReflectiveOperationException {
        Integer known = simplexIds.get(noise);
        if (known != null) {
            return known;
        }
        if (!noise.getClass().getName().equals(SYNTH + "SimplexNoise")) {
            throw new UnsupportedException("noise " + noise.getClass().getName());
        }
        int id = writer.addSimplex(ProgramWriter.record(out -> writeGradient(out, noise)));
        simplexIds.put(noise, id);
        return id;
    }

    private static void writeGradient(java.io.DataOutputStream out, Object gradient) throws IOException {
        out.writeDouble(d(gradient, "offsetX"));
        out.writeDouble(d(gradient, "offsetY"));
        out.writeDouble(d(gradient, "offsetZ"));
        out.write((byte[]) get(gradient, "perms"));
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                continue;
            }
        }
        return null;
    }

    private static Object get(Object target, String name) {
        try {
            if (target.getClass().isRecord()) {
                for (RecordComponent component : target.getClass().getRecordComponents()) {
                    if (component.getName().equals(name)) {
                        Method accessor = component.getAccessor();
                        accessor.setAccessible(true);
                        return accessor.invoke(target);
                    }
                }
            }
            Field field = findField(target.getClass(), name);
            if (field == null) {
                throw new NoSuchFieldException(name);
            }
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(target.getClass().getName() + "." + name, e);
        }
    }

    private static int i(Object target, String name) {
        return ((Number) get(target, name)).intValue();
    }

    private static float f(Object target, String name) {
        return ((Number) get(target, name)).floatValue();
    }

    private static double d(Object target, String name) {
        return ((Number) get(target, name)).doubleValue();
    }
}
