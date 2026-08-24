package parzival.cataclysm.mixin.morph;

import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops a player logging out from deleting the player they were sitting on.
 *
 * <h2>What vanilla does, and why it is catastrophic here</h2>
 * <p>{@code PlayerManager#remove} contains this, in spirit:</p>
 * <pre>
 * if (player.hasVehicle()) {
 *     Entity root = player.getRootVehicle();
 *     if (root.hasPlayerRider()) {
 *         player.stopRiding();
 *         root.streamSelfAndPassengers().forEach(e -&gt; e.setRemoved(UNLOADED_WITH_PLAYER));
 *     }
 * }
 * </pre>
 * <p>That is written for boats and horses: log out in a boat and the boat goes away with you, rather
 * than being left bobbing in the sea forever. It assumes a vehicle is scenery.</p>
 *
 * <p>A morph vehicle is <b>another player</b>, still online. Vanilla therefore calls
 * {@code setRemoved} on them — and a removed-but-connected player is a ghost: gone from the entity
 * lookup, invisible to everyone, no longer tracked for chunk updates. The reported symptom was
 * precise and is exactly this shape: the two players could no longer see each other, and blocks one
 * placed were <em>solid but invisible</em> to the other, because the block change never reached a
 * client the server had stopped tracking.</p>
 *
 * <h2>The fix</h2>
 * <p>Detach before vanilla looks. With no vehicle, {@code hasVehicle()} is false and the branch
 * never runs. Passengers are dropped in the same pass so the mirror case — the mount logging out and
 * leaving a rider attached to an entity that no longer exists — is closed too.</p>
 *
 * <p>Worth noting this is reachable without morphs at all: Carry On also makes players ride players,
 * so the same landmine sits under carrying somebody and logging out.</p>
 */
@Mixin(PlayerManager.class)
public abstract class PlayerManagerLogoutRidingMixin {

    @Inject(method = "remove", at = @At("HEAD"))
    private void cataclysm$detachFromPlayerMountsBeforeLogout(ServerPlayerEntity player, CallbackInfo ci) {
        if (player.hasVehicle() && player.getRootVehicle() instanceof PlayerEntity) {
            player.stopRiding();
        }

        // Copied, because stopRiding mutates the list we would otherwise be walking.
        for (Entity passenger : List.copyOf(player.getPassengerList())) {
            if (passenger instanceof PlayerEntity) {
                passenger.stopRiding();
            }
        }
    }
}
