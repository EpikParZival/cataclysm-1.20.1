package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.morph.client.ClientMorphs;

/**
 * Sits a <em>mob</em> morph down when its wearer is riding something.
 *
 * <p>{@code LivingEntityRenderer.render} opens with {@code model.riding = entity.hasVehicle()}, and
 * that single boolean is what folds a model's legs into a saddle — it is why a zombie on a horse
 * sits instead of standing on its back. A proxy has no vehicle and never can, since it is not in
 * the world at all, so a mounted mob morph rode bolt upright.</p>
 *
 * <p>Redirected rather than given a real vehicle: making the proxy an actual passenger of the horse
 * would drag in position handling, dismount handling and passenger lists, all to change the value
 * of a render flag. Ordinal 0 because this is the first of three {@code hasVehicle} calls in the
 * method and the only one feeding {@code riding} — the later two decide shadow and nameplate
 * behaviour, which should keep answering about the proxy itself.</p>
 *
 * <p><b>Player forms do not come through here</b>, and no longer need to: they are drawn as the
 * wearer's own entity, which is genuinely in the boat. This mixin exists only for the forms that
 * still require a separate body to read a different model from.</p>
 */
@Mixin(LivingEntityRenderer.class)
public class MorphRidingPoseMixin {

    @Redirect(
            method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/LivingEntity;hasVehicle()Z",
                    ordinal = 0))
    private boolean cataclysm$rideAsTheWearerDoes(LivingEntity entity) {
        PlayerEntity wearer = ClientMorphs.ownerOfProxy(entity);
        return wearer != null ? wearer.hasVehicle() : entity.hasVehicle();
    }
}
