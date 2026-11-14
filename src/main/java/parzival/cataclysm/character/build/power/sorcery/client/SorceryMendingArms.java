package parzival.cataclysm.character.build.power.sorcery.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import parzival.cataclysm.character.build.power.sorcery.Sorcery;
import parzival.cataclysm.mixin.character.build.power.sorcery.HeldItemRendererSorceryAccessor;

/**
 * Mending the bubble in first person, both your arms raised (2026-10-21: "two beams almost in the middle of
 * your screen, and only one arm that isn't even in the air"): in place of whatever the hands hold, both arms
 * as vanilla draws an empty one, coming up from the corners of the view and reaching up and out at the
 * bubble over the moment the arms go up. Drawn through vanilla's own arm, so its glow and the hands it
 * captures ({@link SorceryHand}) are the ones the beams leave.
 */
public final class SorceryMendingArms {

    private SorceryMendingArms() {
    }

    /** From {@code HeldItemRendererSorceryMixin}: true if the arms were drawn raised, and nothing else is. */
    public static boolean render(HeldItemRenderer renderer, float tickDelta, MatrixStack matrices,
                                 VertexConsumerProvider.Immediate consumers, ClientPlayerEntity player, int light) {
        SorceryClient.Seen seen = SorceryClient.SEEN.get(player.getId());
        if (seen == null || (seen.flags & Sorcery.MENDING) == 0 || player.isInvisible()) return false;
        float up = MathHelper.clamp((SorceryClient.ticks + tickDelta - seen.mendStart) / 7.0F, 0.0F, 1.0F);
        up = up * up * (3.0F - 2.0F * up);
        float tremble = 0.6F * MathHelper.sin((SorceryClient.ticks + tickDelta) * 1.7F);
        for (Arm arm : Arm.values()) {
            float side = arm == Arm.RIGHT ? 1.0F : -1.0F;
            matrices.push();
            matrices.translate(side * 0.1F * up, -0.08F * up, 0.0F);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees((42.0F + tremble * side) * up));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 14.0F * up));
            ((HeldItemRendererSorceryAccessor) renderer).cataclysm$renderArmHoldingItem(matrices, consumers, light, 0.0F, 0.0F, arm);
            matrices.pop();
        }
        consumers.draw();
        return true;
    }
}
