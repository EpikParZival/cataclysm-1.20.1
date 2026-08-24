package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.morph.MorphHolder;
import parzival.cataclysm.morph.MorphState;
import parzival.cataclysm.morph.client.MorphEyes;

/**
 * Puts the view where the form's eyes are, and pulls it back by how big the form is.
 */
@Mixin(Camera.class)
public abstract class CameraMorphMixin {

    @Shadow private Entity focusedEntity;

    /** A player's height, the yardstick everything is scaled against. */
    private static final double PLAYER_HEIGHT = 1.8D;

    /** How hard size pulls the third-person camera. Raise for a stronger effect. */
    private static final double DISTANCE_SIZE_EXPONENT = 0.8D;

    private static final double MIN_DISTANCE_SCALE = 0.25D;
    private static final double MAX_DISTANCE_SCALE = 3.0D;

    /**
     * Sits the camera at the drawn head rather than at vanilla's gameplay eye height.
     *
     * <p>Redirecting this one call is the entire change: {@code updateEyeHeight} is the only place
     * the camera asks for it, and {@code Entity#getEyeY} reads the backing field instead — so every
     * ray, projectile and reach check keeps vanilla's number and the server never sees a difference.
     * See {@link MorphEyes} for why vanilla's number is the wrong one to look out of.</p>
     */
    @Redirect(
            method = "updateEyeHeight",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;getStandingEyeHeight()F")
    )
    private float cataclysm$lookOutOfTheMorphsEyes(Entity entity) {
        float drawn = MorphEyes.drawnEyeHeight(entity);
        return drawn > 0.0F ? drawn : entity.getStandingEyeHeight();
    }

    /**
     * Scales how far back third person sits with the size of the form.
     *
     * <p>This is the cue that actually sells scale, and the reason the earlier attempt at it — a
     * field-of-view tweak — felt wrong: widening the lens distorts the world, whereas moving the
     * camera keeps every proportion honest and simply stands you further from a bigger body. A
     * chicken is followed closely and reads as tiny; a ghast needs the room and reads as enormous.</p>
     *
     * <p>Scaled by height rather than a flat offset so it holds at both extremes, and clamped so a
     * four-block ghast cannot shove the camera through a hillside.</p>
     */
    @ModifyVariable(method = "clipToSpace", at = @At("HEAD"), argsOnly = true)
    private double cataclysm$scaleThirdPersonDistance(double desiredDistance) {
        if (!(focusedEntity instanceof PlayerEntity player)
                || !(focusedEntity instanceof MorphHolder holder)
                || holder.cataclysm$getMorph().kind() != MorphState.Kind.ENTITY) {
            return desiredDistance;
        }

        double height = player.getHeight();
        if (height <= 0.0D) {
            return desiredDistance;
        }

        double scale = MathHelper.clamp(
                Math.pow(height / PLAYER_HEIGHT, DISTANCE_SIZE_EXPONENT),
                MIN_DISTANCE_SCALE, MAX_DISTANCE_SCALE);

        return desiredDistance * scale;
    }
}
