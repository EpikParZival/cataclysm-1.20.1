package parzival.cataclysm.mixin.morph.client;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import parzival.cataclysm.morph.client.MorphGuiContext;
import parzival.cataclysm.morph.client.MorphNameTransition;
import parzival.cataclysm.morph.client.render.MorphBandContext;
import parzival.cataclysm.morph.client.render.MorphFormOverride;
import parzival.cataclysm.morph.client.render.MorphLabelContext;

/**
 * Keeps a morph's name off the inventory portrait, and off the transformation band.
 *
 * <p>Vanilla draws no name over your own player in the inventory. A morph proxy is a real player
 * entity, and {@code PlayerEntity} always reports {@code shouldRenderName()} as true, so once the
 * portrait became a proxy a username appeared there — different from every other screen in the
 * game, which is what made it read as broken rather than as a feature.</p>
 *
 * <p>The band pass reaches this for a different reason and needs the same answer: it draws the body
 * a <b>second</b> time, so the label would be drawn twice — and the second copy goes through an
 * additive layer, which would put a blown-out white duplicate over the first.</p>
 *
 * <p>Both are scoped, so the disguise still wears its name in the world where it belongs.</p>
 */
@Mixin(EntityRenderer.class)
public class MorphLabelInGuiMixin {

    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    private void cataclysm$noLabelInGui(Entity entity, net.minecraft.text.Text text,
                                        net.minecraft.client.util.math.MatrixStack matrices,
                                        net.minecraft.client.render.VertexConsumerProvider vertexConsumers,
                                        int light, CallbackInfo ci) {
        if (MorphGuiContext.isDrawingIntoGui() || MorphBandContext.isDrawingBand()) {
            ci.cancel();
            return;
        }

        if (!(entity instanceof net.minecraft.entity.player.PlayerEntity player)) return;

        // A transformation into a mob or a block wipes the name away a character at a time. Once it is
        // gone the label must be cancelled rather than drawn empty: vanilla still paints the background
        // behind an empty string, leaving a small dark box over a body with no name in it.
        if (MorphNameTransition.isWipedAway(player)) {
            ci.cancel();
            return;
        }

        // A crossfade draws the body three times and each draw would draw its own label. The text
        // overlaps exactly so it looks unchanged, but the background is translucent and three stacked
        // copies are visibly darker than every other nameplate in the world.
        if (MorphFormOverride.isActive() && !MorphLabelContext.claim()) {
            ci.cancel();
        }
    }
}
