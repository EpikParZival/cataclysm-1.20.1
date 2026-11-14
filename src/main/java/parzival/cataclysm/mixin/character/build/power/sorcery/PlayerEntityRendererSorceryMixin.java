package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryArmGlow;

/**
 * Your own arm in first person crackles too while it casts. {@code renderRightArm} and
 * {@code renderLeftArm} draw the arm the first person view holds out, and its sleeve; the glow goes over
 * them. On the body it is a feature of the renderer instead, which the first-person arm never passes
 * through. And where the arm is drawn is where its hand is, for what Sorcery draws at it ({@code SorceryHand}).
 *
 * <h2>After the arm, outside {@code renderArm} (2026-10-21)</h2>
 * <p>Entity Texture Features draws the first-person arm itself, and cancels {@code renderArm} at its
 * {@code setAngles}, whenever the player's skin has ETF features (emissive eyes, say): so for a real
 * account with such a skin, a hook at the end of {@code renderArm} never ran. No glow on the arm, and with
 * no hand ever captured, the bolt in the hand in a guessed place; in the dev client, with a plain offline
 * skin, ETF never cancels, which is why the two looked different. The end of the two methods that call it
 * is reached however the arm was drawn. The glow must come after the arm, not before it: drawn first, the
 * arm drawn after paints over it. The arm is posed again here as vanilla poses it (the same zero angles
 * and pitch; doing it twice changes nothing), in case whoever drew it did not leave it so.</p>
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererSorceryMixin {

    @Inject(method = "renderRightArm", at = @At("TAIL"))
    private void cataclysm$rightArmGlow(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                        AbstractClientPlayerEntity player, CallbackInfo ci) {
        PlayerEntityModel<AbstractClientPlayerEntity> model = ((PlayerEntityRenderer) (Object) this).getModel();
        cataclysm$glow(matrices, vertexConsumers, light, player, model.rightArm, model.rightSleeve);
    }

    @Inject(method = "renderLeftArm", at = @At("TAIL"))
    private void cataclysm$leftArmGlow(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                       AbstractClientPlayerEntity player, CallbackInfo ci) {
        PlayerEntityModel<AbstractClientPlayerEntity> model = ((PlayerEntityRenderer) (Object) this).getModel();
        cataclysm$glow(matrices, vertexConsumers, light, player, model.leftArm, model.leftSleeve);
    }

    private void cataclysm$glow(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
                                AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve) {
        PlayerEntityRenderer self = (PlayerEntityRenderer) (Object) this;
        PlayerEntityModel<AbstractClientPlayerEntity> model = self.getModel();
        model.handSwingProgress = 0.0F;
        model.sneaking = false;
        model.leaningPitch = 0.0F;
        model.setAngles(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        arm.pitch = 0.0F;
        sleeve.pitch = 0.0F;
        SorceryArmGlow.capture(self, matrices, arm);
        SorceryArmGlow.firstPerson(self, matrices, vertexConsumers, light, player, arm, sleeve);
    }
}
