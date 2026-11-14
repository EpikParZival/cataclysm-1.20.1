package parzival.cataclysm.mixin.compat;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.build.power.morphing.client.render.BlockFormRenderer;

/**
 * A player wearing a light-giving block gives off its light.
 *
 * <p>LambDynamicLights decides how bright each entity is in {@code LambDynLights.getLuminanceFrom},
 * which its entity light-source mixins call every tick. The answer is raised to the worn block's own
 * luminance, so a torch form lights its surroundings like a torch and an unlit candle does not.
 * Held items still count: the brighter of the two wins.</p>
 *
 * <p><b>Optional.</b> {@link Pseudo} with {@code require = 0}: without LambDynamicLights the class is
 * not there and this is skipped, and nothing else depends on it. The method is named in intermediary
 * with remapping off, because this mod does not build against LambDynamicLights and so has nothing to
 * remap it from; that is the name it has in every real game, which is the only place it runs.</p>
 */
@Pseudo
@Mixin(targets = "dev.lambdaurora.lambdynlights.LambDynLights", remap = false)
public abstract class LambDynLightsBlockFormMixin {

    @Inject(method = "getLuminanceFrom(Lnet/minecraft/class_1297;)I", at = @At("RETURN"),
            cancellable = true, require = 0, remap = false)
    private static void cataclysm$glowLikeTheBlock(Entity entity, CallbackInfoReturnable<Integer> cir) {
        int block = BlockFormRenderer.luminanceOf(entity);
        if (block > cir.getReturnValueI()) {
            cir.setReturnValue(block);
        }
    }
}
