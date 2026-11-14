package parzival.cataclysm.mixin.hurling.client;

import dev.doctor4t.arsenal.client.render.feature.BackWeaponFeatureRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.hurling.HurlingBackSlotHelper;

import parzival.cataclysm.character.build.power.morphing.client.render.MorphRenderScopes;

@Mixin(value = BackWeaponFeatureRenderer.class, remap = false)
public abstract class DisabledArsenalBackWeaponFeatureRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private void cataclysm$hideDisabledHurledWeaponOnBack(
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            AbstractClientPlayerEntity player,
            float limbAngle,
            float limbDistance,
            float tickDelta,
            float animationProgress,
            float headYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (HurlingBackSlotHelper.shouldHideBackWeaponRender(HurlingBackSlotHelper.getBackWeapon(player))) {
            ci.cancel();
            return;
        }

        // Marks this geometry as back-mounted for the morph transformation, which cannot otherwise
        // tell it from a held item: both are item models on the block atlas. They move for
        // different reasons — a held weapon follows the arm, this one is nudged clear of a cape —
        // so the rim has to fire on different conditions for each.
        MorphRenderScopes.pushBackMounted();
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void cataclysm$endBackMounted(
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            AbstractClientPlayerEntity player,
            float limbAngle,
            float limbDistance,
            float tickDelta,
            float animationProgress,
            float headYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        MorphRenderScopes.popBackMounted();
    }
}
