package parzival.cataclysm.mixin.character.build.power.morphing.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import parzival.cataclysm.character.build.power.morphing.MorphTraits;

/**
 * The view height, sampled per frame instead of per tick.
 *
 * <p>A changing form's eye height is worked out from the transformation's progress, and progress is
 * counted in ticks — so the camera climbed a cat's worth of height in twenty discrete steps a second
 * and the whole change juddered. The position beside it does not: vanilla interpolates that between
 * the last tick and this one, which is why walking is smooth and this was not.</p>
 *
 * <p>So the same function is asked the same question with a tick delta. This is not a second opinion
 * about where the eyes are — it is the one opinion, sampled where the frame actually is, and it agrees
 * with the per-tick answer exactly at every tick boundary.</p>
 *
 * <p>Client only, and narrowed to the one call that feeds the camera. {@code getStandingEyeHeight} is
 * read in a dozen places that want a settled number — the reach check, the projectile origin — and
 * none of them should be told about half a frame.</p>
 */
@Mixin(Entity.class)
public abstract class MorphCameraHeightMixin {

    @WrapOperation(
            method = "getCameraPosVec",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getStandingEyeHeight()F"))
    private float cataclysm$smoothTheView(Entity self, Operation<Float> original) {
        float settled = original.call(self);
        if (!(self instanceof PlayerEntity player)) return settled;

        return MorphTraits.eyeHeightFor(player, settled, MinecraftClient.getInstance().getTickDelta());
    }
}
