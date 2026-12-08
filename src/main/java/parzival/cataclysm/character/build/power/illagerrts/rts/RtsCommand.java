package parzival.cataclysm.character.build.power.illagerrts.rts;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public final class RtsCommand {
    private RtsCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("illagerrts")
                        .requires(source -> source.hasPermissionLevel(2)
                                || source.getEntity() instanceof ServerPlayerEntity player
                                && RtsEngine.authorized(player))
                        .then(CommandManager.literal("summon_royal_guards")
                                .executes(context -> parzival.cataclysm.character.build.power.illagerrts.raid.RoyalGuards.summon(context.getSource())))
                        .then(CommandManager.literal("materials").then(CommandManager.literal("add")
                                .then(CommandManager.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> add(context.getSource(), IntegerArgumentType.getInteger(context, "amount"), false)))))
                        .then(CommandManager.literal("population").then(CommandManager.literal("add")
                                .then(CommandManager.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> add(context.getSource(), IntegerArgumentType.getInteger(context, "amount"), true)))))
                        .then(CommandManager.literal("timeskip")
                                .executes(context -> skip(context.getSource(), 30))
                                .then(CommandManager.argument("minutes", IntegerArgumentType.integer(1, 1440))
                                        .executes(context -> skip(context.getSource(), IntegerArgumentType.getInteger(context, "minutes")))))));
    }

    private static int skip(ServerCommandSource source, int minutes) {
        var state = RtsState.get(source.getServer());
        int ticks = minutes * 1200;
        int populationBefore = state.population();
        RtsEngine.advancePopulation(state, ticks);
        int projects = 0;
        for (var job : state.buildings) if (!job.complete && job.workTicks < job.kind.ticks()) {
            job.workTicks = Math.min(job.kind.ticks(), job.workTicks + ticks * RtsEngine.buildSpeed(state, job));
            projects++;
        }
        state.markDirty();
        RtsNetwork.syncWearers(source.getServer());
        String feedback = "Skipped " + minutes + " minutes of RTS time. Advanced " + projects
                + " construction project(s). Population: +" + (state.population() - populationBefore)
                + ". Builders will place the remaining blocks faster. Unloaded or blocked sites wait until available.";
        source.sendFeedback(() -> Text.literal(feedback), false);
        return minutes;
    }

    private static int add(ServerCommandSource source, int requested, boolean population) {
        var state = RtsState.get(source.getServer());
        int added = requested;
        if (population) {
            added = Math.min(requested, Math.max(0, RtsConfig.INSTANCE.maxPopulation - state.population()));
            if (added == 0) {
                source.sendError(Text.literal("Population is already at the limit of " + RtsConfig.INSTANCE.maxPopulation + "."));
                return 0;
            }
            state.grantedPopulation += added;
        } else {
            if ((long) state.materials + requested > Integer.MAX_VALUE) {
                source.sendError(Text.literal("Material limit exceeded. Use a smaller amount."));
                return 0;
            }
            state.materials += added;
        }
        state.markDirty();
        RtsNetwork.syncWearers(source.getServer());
        String feedback = "Added " + added + (population ? " population" : " materials")
                + " to the Arch-Illager. " + (population ? "Population: " + state.population() + "/" + RtsConfig.INSTANCE.maxPopulation : "Materials: " + state.materials) + ".";
        source.sendFeedback(() -> Text.literal(feedback), false);
        return added;
    }
}
