package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.MorphHolder;
import parzival.cataclysm.character.build.power.morphing.MorphState;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;

/**
 * Every morph hook on {@code ClientPlayerEntity}: how a form moves.
 *
 * <p>One mixin per target class. The sections below were separate mixins ({@code MobFormAutoJumpMixin}, {@code FlyingMorphVerticalKeysMixin}),
 * each still under the note that explained it, in the order they were applied before.</p>
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMorphMixin {

    // ================================================================================================
    // MobFormAutoJumpMixin
    // ================================================================================================
    /*
     * An animal walks up a step without being told to.
     *
     * <p>Every mob in the game has a step height that carries it over a block without a jump, and a player
     * has half of one — so a morph that has to jump onto every slab reads as a person in a suit. Vanilla
     * already has the behaviour and a switch for it; this holds the switch on while the suit is on, and
     * leaves the player's own setting alone for when it comes off.</p>
     *
     * <p>{@code isAutoJumpEnabled} rather than the field behind it, because {@code shouldAutoJump} asks
     * through this method and everything else about the jump — the ledge test, the cooldown, the vehicle
     * check — is then vanilla's as usual.</p>
     */

    @Inject(method = "isAutoJumpEnabled", at = @At("HEAD"), cancellable = true)
    private void cataclysm$mobsStepUp(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof MorphHolder holder
                && holder.cataclysm$getMorph().kind() == MorphState.Kind.ENTITY) {
            cir.setReturnValue(true);
        }
    }

    // ================================================================================================
    // FlyingMorphVerticalKeysMixin
    // ================================================================================================
    /*
     * On wings, up and down are the look and nothing else.
     *
     * <p>{@code MorphWings} adds the pitch to the flight, but vanilla's own two keys were still there
     * underneath it — hold space and a bat still rose like an operator in creative, which is the exact thing
     * the pitch was there to replace. Both have to go for either to mean anything.</p>
     *
     * <p>The flight speed is what the vertical is computed from, and inside
     * {@code ClientPlayerEntity.tickMovement} it is read <b>once</b>, in that one block — verified in the
     * compiled method, not assumed — so zeroing it there takes the jump and sneak lift away and touches
     * nothing else. The horizontal is untouched: it comes from the movement input and vanilla's own
     * strafing speed, neither of which is this.</p>
     *
     * <p>Wrapped rather than redirected, since flight is a popular thing for a mod to have an opinion about.</p>
     */

    @WrapOperation(
            method = "tickMovement",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/player/PlayerAbilities;getFlySpeed()F"))
    private float cataclysm$noLiftFromTheKeys(PlayerAbilities abilities, Operation<Float> original) {
        PlayerEntity self = (PlayerEntity) (Object) this;

        // A creative operator keeps their own flight exactly as it is; only a borrowed pair of wings
        // changes how up and down work.
        if (!abilities.creativeMode && MorphTraits.has(self, MorphTraits.Trait.FLIGHT)) {
            return 0.0F;
        }

        return original.call(abilities);
    }
}
