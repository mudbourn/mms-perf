package info.mudbourn.mmsperf.compat;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class BwgCommand {

    private BwgCommand() {
    }

    // Builds /mmswg bwg with the cache and skip counters.
    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("bwg").executes(context -> {
            context.getSource().sendSuccess(() -> Component.literal(BwgBiomeCache.summary()), false);
            context.getSource().sendSuccess(() -> Component.literal(BwgBiomeSkip.summary()), false);
            return 1;
        });
    }
}
