package info.mudbourn.mmsperf.worldgen.rust;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import info.mudbourn.mmsperf.MmsPerf;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class RustCommand {

    private RustCommand() {
    }

    // Builds /mmswg rust with the load state and density counters.
    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("rust").executes(context -> {
            CommandSourceStack source = context.getSource();
            String status = RustNative.loaded()
                ? "loaded, native " + RustNative.nativeVersion()
                : "not loaded (" + RustNative.failure() + ")";
            source.sendSuccess(
                () -> Component.literal(
                    "rust.noise_mode=" + MmsPerf.config.rust.noiseMode + " library " + status + ", " + RustNative.selfTestResult()
                ),
                false
            );
            source.sendSuccess(() -> Component.literal(RustDensity.summary()), false);
            RustDensity.unsupportedTypes().forEach(
                (type, count) -> source.sendSuccess(() -> Component.literal("on vanilla: " + type + " x" + count), false)
            );
            return RustNative.loaded() ? 1 : 0;
        });
    }
}
