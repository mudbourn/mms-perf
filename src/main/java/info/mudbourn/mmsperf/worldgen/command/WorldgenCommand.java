package info.mudbourn.mmsperf.worldgen.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import info.mudbourn.mmsperf.compat.BwgCommand;
import info.mudbourn.mmsperf.worldgen.parity.ParityCommand;
import info.mudbourn.mmsperf.worldgen.prechunk.PreChunkCommand;
import info.mudbourn.mmsperf.worldgen.router.RouterCommand;
import info.mudbourn.mmsperf.worldgen.rust.RustCommand;
import info.mudbourn.mmsperf.worldgen.sched.SchedCommand;
import info.mudbourn.mmsperf.worldgen.templates.TemplateCache;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class WorldgenCommand {

    private WorldgenCommand() {
    }

    // Registers /mmswg with each phase's subcommands.
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mmswg")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        root.then(BwgCommand.build());
        root.then(SchedCommand.build());
        root.then(ParityCommand.build());
        root.then(RouterCommand.build());
        root.then(RustCommand.build());
        root.then(TemplateCache.build());
        root.then(PreChunkCommand.build());
        dispatcher.register(root);
    }
}
