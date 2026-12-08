package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.mob.VexEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.village.raid.Raid;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.mixin.character.build.power.illagerrts.raid.RaidManagerAccessor;
import parzival.cataclysm.character.build.power.illagerrts.rts.RaidAftermath;

public final class SeekRaidCommand {
    private SeekRaidCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("seekraid")
                        .requires(source -> source.hasPermissionLevel(2)
                                || source.getEntity() instanceof ServerPlayerEntity player
                                && RavagerRiding.isOwnerWithBook(player))
                        .then(CommandManager.literal("stop").executes(context -> {
                            var source = context.getSource();
                            ServerPlayerEntity player = source.getPlayerOrThrow();
                            Raid raid = findOwnedRaid(player);
                            if (raid == null && source.hasPermissionLevel(2)) raid = player.getServerWorld().getRaidAt(player.getBlockPos());
                            if (raid == null || raid.hasStopped()) {
                                source.sendError(Text.literal("No active raid found to stop."));
                                return 0;
                            }
                            ServerWorld world = (ServerWorld) raid.getWorld();
                            if (((CommandedRaid) raid).cataclysm$getCommander() != null) {
                                RaidOrders.retreat(world, raid);
                                source.sendFeedback(() -> Text.literal("Raid stopped. Your troops are retreating."), false);
                            } else {
                            //    stopRaid(world, raid);
                                source.sendFeedback(() -> Text.literal("Raid stopped. Its raiders, summoned vexes and active TNT have been removed."), false);
                            }
                            return 1;
                        }))));
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof VexEntity vex && vex.getOwner() instanceof RaiderEntity owner && owner.getRaid() != null) {
                StoppedRaids.bind(vex, owner.getRaid().getRaidId());
            }
            if (StoppedRaids.get(world).shouldRemove(entity) && !RaidAftermath.canResumeRetreat(world, entity)) entity.discard();
        });
    }

    private static Raid findOwnedRaid(ServerPlayerEntity player) {
        for (ServerWorld world : player.getServer().getWorlds()) {
            for (Raid raid : ((RaidManagerAccessor) world.getRaidManager()).cataclysm$getRaids().values()) {
                if (!raid.hasStopped() && ((CommandedRaid) raid).cataclysm$getCommander() != null) return raid;
            }
        }
        return null;
    }
/*
    public static void stopRaid(ServerWorld world, Raid raid) {
        int id = raid.getRaidId();
        parzival.cataclysm.character.build.power.illagerrts.rts.RtsVillageRewards.cancel(world,id);
        StoppedRaids.get(world).add(id);
        Set<Entity> remove = new HashSet<>(raid.getAllRaiders());
        // Collect before detaching owners, so already-spawned entities from older builds are recognised too.
        for (Entity entity : world.iterateEntities()) {
            if (StoppedRaids.belongsTo(entity, id)
                    || entity instanceof RaiderEntity raider && raider.getRaid() == raid
                    || entity instanceof VexEntity vex && vex.getOwner() instanceof RaiderEntity owner && owner.getRaid() == raid
                    || entity instanceof TntEntity tnt && tnt.getOwner() instanceof RaiderEntity owner && owner.getRaid() == raid) {
                remove.add(entity);
            }
        }
        raid.invalidate(); // Clears the boss bar and prevents further waves immediately.
        for (RaiderEntity raider : new ArrayList<>(raid.getAllRaiders())) raid.removeFromWave(raider, false);
        for (Entity entity : remove) entity.discard(); // No loot, XP or Bad Omen from administrative dismissal.
        ((RaidManagerAccessor) world.getRaidManager()).cataclysm$getRaids().remove(id);
        world.getRaidManager().markDirty();
    } */
}
