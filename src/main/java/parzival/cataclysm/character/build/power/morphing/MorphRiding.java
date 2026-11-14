package parzival.cataclysm.character.build.power.morphing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityPassengersSetS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;

/**
 * Lets people climb on a morph that is worth climbing on.
 *
 * <p>Vanilla already allows one entity to ride another and a player is no exception — {@code /ride}
 * does exactly this — so mounting is a single {@code startRiding} call. What was missing is anything
 * that offers it: a morphed player is still a player, and right-clicking a player normally does
 * nothing.</p>
 *
 * <p>Steering is deliberately not wired up. The rider is a passenger and Parzival walks where
 * Parzival likes, which is both simpler and considerably funnier than handing over the reins.</p>
 */
public final class MorphRiding {

    private MorphRiding() {}

    /** Mount UUID → the entity id it was carrying last tick, or -1 for nobody. */
    private static final Map<UUID, Integer> CARRYING = new HashMap<>();

    private static final int NOBODY = -1;

    public static void register() {
        // Announcing only on mounting was half a fix: getting off has exactly the same problem in
        // reverse, and a client that misses the dismount keeps drawing a rider who has walked away.
        // Watching for the relationship changing at all covers mounting, dismounting, dying and
        // disconnecting through one path instead of needing a hook for each.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                int carrying = player.getPassengerList().isEmpty()
                        ? NOBODY
                        : player.getPassengerList().get(0).getId();

                Integer before = CARRYING.put(player.getUuid(), carrying);
                if (before != null && before != carrying) {
                    announceMount(player);
                }
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                CARRYING.remove(handler.getPlayer().getUuid()));

        UseEntityCallback.EVENT.register((rider, world, hand, target, hitResult) -> {
            if (world.isClient || !(target instanceof PlayerEntity mount)) {
                return ActionResult.PASS;
            }

            if (!MorphTraits.has(mount, MorphTraits.Trait.RIDEABLE)) {
                return ActionResult.PASS;
            }

            // Sneak-clicking stays free for whatever else the player meant to do, and somebody
            // already sitting on something shouldn't be yanked across.
            if (rider.isSneaking() || rider.hasVehicle() || rider == mount) {
                return ActionResult.PASS;
            }

            if (!rider.startRiding(mount)) {
                return ActionResult.PASS;
            }

            announceMount(mount);
            return ActionResult.SUCCESS;
        });
    }

    /**
     * Re-states who is riding whom — or nobody — to everyone who can see it.
     *
     * <p>Not redundant, and the reason is a quirk worth knowing: once an entity has a vehicle,
     * {@code EntityTrackerEntry} <b>stops syncing its position</b> and sends rotation alone, because
     * every client is expected to derive a passenger's position from the vehicle itself. A client
     * that misses the passenger packet therefore doesn't merely lag — it leaves the rider pinned to
     * the mount, or standing where they last were, with nothing ever correcting it.</p>
     *
     * <p>The packet carries the mount's <em>whole</em> passenger list, so an empty list is how a
     * dismount is expressed. One announcement therefore serves both directions.</p>
     */
    private static void announceMount(PlayerEntity mount) {
        if (!(mount instanceof ServerPlayerEntity server)) {
            return;
        }

        EntityPassengersSetS2CPacket packet = new EntityPassengersSetS2CPacket(server);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(server)) {
            viewer.networkHandler.sendPacket(packet);
        }
        server.networkHandler.sendPacket(packet);
    }
}
