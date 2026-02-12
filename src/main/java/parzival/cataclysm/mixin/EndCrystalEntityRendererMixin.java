package parzival.cataclysm.mixin;

import net.minecraft.client.render.entity.EndCrystalEntityRenderer;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EndCrystalEntityRenderer.class)
public class EndCrystalEntityRendererMixin {

    @Unique
    private static final String NO_BOB_TAG = "cataclysm_no_bob";

    // Yarn 1.20.1: EndCrystalEntityRenderer has a helper like this.
    @Shadow
    private static float getYOffset(EndCrystalEntity entity, float tickDelta) {
        throw new AssertionError();
    }

    /**
     * Replace vanilla bobbing offset with 0 ONLY for our tagged fake crystals.
     * Rotation stays vanilla because we don't touch it.
     */
    @Redirect(
            method = "render(Lnet/minecraft/entity/decoration/EndCrystalEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/EndCrystalEntityRenderer;getYOffset(Lnet/minecraft/entity/decoration/EndCrystalEntity;F)F"
            )
    )
    private float cataclysm$noBobYOffset(EndCrystalEntity entity, float tickDelta) {
        Text name = (entity == null) ? null : entity.getCustomName();
        if (name != null && NO_BOB_TAG.equals(name.getString())) {
            return 0.0F;
        }
        return getYOffset(entity, tickDelta);
    }
}
