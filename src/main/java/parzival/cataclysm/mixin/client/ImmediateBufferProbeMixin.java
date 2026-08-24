package parzival.cataclysm.mixin.client;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.morph.client.render.FormClipProvider;
import parzival.cataclysm.morph.client.render.MorphFormOverride;
import parzival.cataclysm.morph.client.render.RenderLayerTextures;

/**
 * Diagnostic only: names every layer asked of vanilla's immediate provider while the clip trace is on.
 *
 * <h2>The blind spot this exists for</h2>
 * <p>Six diagnostics were added to the transformation's own providers and none of them could ever have
 * seen the layer in question. ETF attaches its emissive data inside
 * {@code VertexConsumerProvider.Immediate.getBuffer} and then fetches the emissive buffer <b>from that
 * Immediate</b> — not from the provider the model was handed. So a transformation's clipper and band
 * are structurally incapable of observing it, whether it is drawn or not, and every "the emissive layer
 * never appears" reading was uninformative rather than damning.</p>
 *
 * <p>This watches the one object that does see it. If {@code etf_skin:<uuid>_e.png} is requested during
 * a transformation, ETF is drawing the glow and the fault is downstream — most likely the immediate
 * provider flushing a layer mid-draw. If it is never requested, ETF is not drawing it, and the fault is
 * in the state ETF reads when deciding to.</p>
 *
 * <p><b>Costs nothing when off.</b> The whole body is behind {@code FormClipProvider.DIAGNOSE}, which is
 * false unless {@code /morphdebug clip} has been used, and each distinct layer is named once.</p>
 */
@Mixin(VertexConsumerProvider.Immediate.class)
public abstract class ImmediateBufferProbeMixin {

    private static final Set<String> CATACLYSM$SEEN = new HashSet<>();

    @Inject(method = "getBuffer", at = @At("RETURN"))
    private void cataclysm$nameLayer(RenderLayer layer, CallbackInfoReturnable<VertexConsumer> cir) {
        if (!FormClipProvider.DIAGNOSE) return;

        // Deduping on the texture alone was wrong and hid the answer: the emissive layer is requested
        // constantly during ordinary rendering, so the first (pre-transformation) request claimed the
        // slot and every request made DURING a transformation was silently dropped. The state of
        // MorphFormOverride is what separates the two — it is set only while the crossfade's passes are
        // running — so it has to be part of the key, not just part of the message.
        boolean transitioning = MorphFormOverride.get() != null;

        String texture = RenderLayerTextures.of(layer).map(Object::toString).orElse("<none>");
        if (CATACLYSM$SEEN.add(texture + "|" + transitioning)) {
            Cataclysm.LOGGER.info("[MorphClip] IMMEDIATE layer: {}  duringTransition={}",
                    texture, transitioning);
        }
    }
}
