package parzival.cataclysm.mixin.morph;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphLoadout;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.MorphTraits;
import parzival.cataclysm.morph.MorphTransition;

/**
 * Carries the morph on the player and makes it physically real.
 *
 * <p>This is <b>common, not client-only</b>, and that matters. The client computes its own
 * collision against its own idea of the player's size, so if only the server knew the new
 * dimensions the two would disagree the moment the box changed — the player would be shoved out
 * of walls, or fall through a gap the server says they don't fit through. Morph state is synced to
 * every client precisely so both sides can derive the same box from the same source here.</p>
 *
 * <p>The state is stored on the entity rather than looked up in a map because this hook runs on
 * both sides: the server can't reach a client cache and the client can't reach {@code MorphManager}.
 * A field read also keeps a very hot path cheap.</p>
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMorphMixin implements MorphHolder {

    @Unique
    private MorphState cataclysm$morph = MorphState.NONE;

    /**
     * Not persisted and not restored on relog, deliberately. A transformation is a second long; a
     * player who logs out inside one should arrive already transformed, not resume a dissolve that
     * started in a session that has ended.
     */
    @Unique
    private MorphTransition cataclysm$transition = MorphTransition.NONE;

    @Override
    public MorphState cataclysm$getMorph() {
        return cataclysm$morph == null ? MorphState.NONE : cataclysm$morph;
    }

    @Override
    public MorphTransition cataclysm$getTransition() {
        return cataclysm$transition == null ? MorphTransition.NONE : cataclysm$transition;
    }

    @Override
    public void cataclysm$setTransition(MorphTransition transition) {
        this.cataclysm$transition = transition == null ? MorphTransition.NONE : transition;
    }

    @Override
    public void cataclysm$setMorph(MorphState state) {
        this.cataclysm$morph = state == null ? MorphState.NONE : state;
    }

    /**
     * Borrowed kits, one per face this player has worn.
     *
     * <p>Kept rather than replaced because a transformation draws two forms at once and each needs its
     * own. Small and bounded by how many people one player imitates in a session, and cheap enough to
     * outlive a morph — which is the point, since the departing form still has to be dressed while it
     * dissolves.</p>
     */
    @Unique
    private final java.util.Map<java.util.UUID, MorphLoadout> cataclysm$loadouts = new java.util.HashMap<>();

    @Override
    public MorphLoadout cataclysm$getLoadoutFor(java.util.UUID imitated) {
        MorphLoadout loadout = imitated == null ? null : cataclysm$loadouts.get(imitated);
        return loadout == null ? MorphLoadout.NONE : loadout;
    }

    @Override
    public void cataclysm$putLoadout(java.util.UUID imitated, MorphLoadout loadout) {
        if (imitated == null) return;
        cataclysm$loadouts.put(imitated, loadout == null ? MorphLoadout.NONE : loadout);
    }

    /**
     * A morph with no opinion on size (an unmorphed player, or a player-form morph) returns null
     * from {@code dimensions()} and falls through to vanilla, which keeps the pose-specific boxes
     * for sneaking, swimming and elytra flight rather than pinning one fixed size.
     */
    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void cataclysm$morphDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        EntityDimensions dimensions = cataclysm$getMorph().dimensions();
        if (dimensions != null) {
            cir.setReturnValue(dimensions);
        }
    }

    /**
     * The eye height comes from {@code MorphTraits}, not from {@code MorphState}, because it is read
     * off a probe instance of the mob — the only thing that knows where a camel's eyes actually are.
     */
    @Inject(method = "getActiveEyeHeight", at = @At("HEAD"), cancellable = true)
    private void cataclysm$morphEyeHeight(EntityPose pose, EntityDimensions dimensions,
                                          CallbackInfoReturnable<Float> cir) {
        float eyeHeight = MorphTraits.eyeHeightFor((PlayerEntity) (Object) this);
        if (eyeHeight >= 0.0F) {
            cir.setReturnValue(eyeHeight);
        }
    }
}
