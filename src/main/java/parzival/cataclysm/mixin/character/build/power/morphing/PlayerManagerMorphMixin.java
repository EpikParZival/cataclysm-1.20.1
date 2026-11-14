package parzival.cataclysm.mixin.character.build.power.morphing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphDisguise;

/**
 * Every morph hook on {@code PlayerManager}.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code PlayerManagerShownNameTargetMixin}, {@code PlayerManagerLogoutRidingMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(PlayerManager.class)
public abstract class PlayerManagerMorphMixin {

    // ================================================================================================
    // PlayerManagerShownNameTargetMixin
    // ================================================================================================
    /*
     * A command can name somebody by the name everybody sees them under: {@code /msg Grand} rather than the
     * account behind Grand.
     *
     * <h2>The account name still wins</h2>
     * <p>Only asked when vanilla has already failed to find anybody by that name, so nothing that resolves
     * today resolves differently. That ordering is the whole safety argument for borrowed faces: while the
     * real owner of a name is online, they are who that name reaches, and a disguise cannot take delivery of
     * their messages. A borrowed name only resolves to the wearer when nobody real answers to it.</p>
     *
     * <p>A character's name has no such caveat — it is simply that player's name here, and the account behind
     * it is not a name anybody types.</p>
     *
     * <p>Suggestions are extended to match ({@code getPlayerNames}), because a name that works but does not
     * complete reads as a name that does not work.</p>
     */

    @Shadow
    public abstract List<ServerPlayerEntity> getPlayerList();

    @Inject(method = "getPlayer(Ljava/lang/String;)Lnet/minecraft/server/network/ServerPlayerEntity;",
            at = @At("RETURN"), cancellable = true)
    private void cataclysm$byShownName(String name, CallbackInfoReturnable<ServerPlayerEntity> cir) {
        if (cir.getReturnValue() != null) return;

        for (ServerPlayerEntity player : getPlayerList()) {
            String shown = MorphDisguise.shownName(player);
            if (shown != null && shown.equalsIgnoreCase(name)) {
                cir.setReturnValue(player);
                return;
            }
        }
    }

    @Inject(method = "getPlayerNames", at = @At("RETURN"), cancellable = true)
    private void cataclysm$suggestShownNames(CallbackInfoReturnable<String[]> cir) {
        String[] names = cir.getReturnValue();
        if (names == null) return;

        List<String> all = new ArrayList<>(List.of(names));
        for (ServerPlayerEntity player : getPlayerList()) {
            String shown = MorphDisguise.shownName(player);

            // Beside the account name rather than instead of it: an operator who knows who somebody
            // really is should not have to work out what they are called today to reach them.
            if (shown != null && all.stream().noneMatch(shown::equalsIgnoreCase)) {
                all.add(shown);
            }
        }

        cir.setReturnValue(all.toArray(String[]::new));
    }

    // ================================================================================================
    // PlayerManagerLogoutRidingMixin
    // ================================================================================================
    /*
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
