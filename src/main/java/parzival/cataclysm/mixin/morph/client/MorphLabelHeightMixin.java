package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import parzival.cataclysm.morph.client.MorphNameTransition;

/**
 * Keeps a transforming player's label at one height instead of letting it follow the body.
 *
 * <p>A transformation swaps the entity's box on a single tick — that is deliberate, and it is what lets
 * both forms be drawn at once without either being wrong. Vanilla hangs the label off
 * {@code getNameLabelHeight}, which reads that live box, so the label teleports halfway through: down to
 * a zombie's shoulder on the way in, back up to head height on the way out. Everything else in the
 * effect is continuous, and the single discontinuity is what reads as broken.</p>
 *
 * <p>Redirected on the call inside {@code renderLabelIfPresent} rather than overriding
 * {@code getNameLabelHeight} on the entity, because that value is not only a label position — it is
 * read for the label's own occlusion checks and by anything else that asks how tall a thing is. Moving
 * the label is a rendering decision and it belongs at the one call site that positions the label.</p>
 */
@Mixin(EntityRenderer.class)
public class MorphLabelHeightMixin {

    @Redirect(
            method = "renderLabelIfPresent",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/Entity;getNameLabelHeight()F"))
    private float cataclysm$steadyLabelHeight(Entity entity) {
        float vanilla = entity.getNameLabelHeight();

        return entity instanceof PlayerEntity player
                ? MorphNameTransition.labelHeightFor(player, vanilla)
                : vanilla;
    }
}
