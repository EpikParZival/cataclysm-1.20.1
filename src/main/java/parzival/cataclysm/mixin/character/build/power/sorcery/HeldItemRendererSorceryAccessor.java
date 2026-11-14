package parzival.cataclysm.mixin.character.build.power.sorcery;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's empty first-person arm, for the arms raised while mending ({@code SorceryMendingArms}). */
@Mixin(HeldItemRenderer.class)
public interface HeldItemRendererSorceryAccessor {

    @Invoker("renderArmHoldingItem")
    void cataclysm$renderArmHoldingItem(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float equipProgress,
                                        float swingProgress, Arm arm);
}
