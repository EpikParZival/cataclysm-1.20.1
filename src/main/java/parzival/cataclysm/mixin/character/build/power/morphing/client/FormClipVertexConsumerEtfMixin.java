package parzival.cataclysm.mixin.character.build.power.morphing.client;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import parzival.cataclysm.character.build.power.morphing.client.render.FormClipVertexConsumer;
import traben.entity_texture_features.features.texture_handlers.ETFTexture;
import traben.entity_texture_features.utils.ETFVertexConsumer;

/**
 * Carries ETF's marker interface on the transformation's clipping vertex consumer.
 *
 * <h2>The bug this fixes</h2>
 * <p>ETF draws a skin's emissive overlay from {@code ModelPart.render}, and the whole thing hangs on
 * one type check:</p>
 *
 * <pre>
 * if (ETFRenderContext.isCurrentlyRenderingEntity()
 *         &amp;&amp; consumer instanceof ETFVertexConsumer etf) {
 *     ETFTexture t = etf.etf$getETFTexture();
 *     if (t.isEmissive() || t.isEnchanted()) ETFUtils2.renderEmissive(t, etf.etf$getProvider(), ...);
 * }
 * </pre>
 *
 * <p>Normally the consumer is a {@code BufferBuilder}, which ETF mixes that interface into, so the
 * check passes. A transformation hands the model a {@link FormClipVertexConsumer} instead — a plain
 * wrapper — the check fails, and <b>ETF silently draws no emissive at all.</b> Nothing errors and
 * nothing logs; the overlay simply stops existing for the duration.</p>
 *
 * <p>What that cost was a whole feature nobody would connect to a vertex wrapper: ETF <b>removes</b>
 * the pixels it treats as emissive from the base skin — on the skin that exposed this, the eye's brown
 * iris and gold pupil at {@code (25-26, 3-4)} — and re-adds them from the overlay. With the overlay
 * gone the base has a hole where the eye was, so the eyes hollowed out for exactly as long as a
 * transformation ran, and came back when it ended.</p>
 *
 * <h2>Third time for this failure class</h2>
 * <p>Sodium checks {@code VertexBufferWriter}, ETF checks {@code ETFVertexConsumer}, and 3D Skin Layers
 * needs its own patch — all of them decide whether to do their job by asking what type the consumer is.
 * <b>Any wrapper around a vertex consumer silently disables every mod that does that</b>, and it fails
 * without a symptom that points anywhere near the wrapper.</p>
 *
 * <h2>Why the provider is ours and not ETF's</h2>
 * <p>{@link #etf$getProvider} returns the {@code FormClipProvider} that handed this clipper out, not the
 * immediate provider underneath. ETF fetches the emissive buffer from whatever it is given, so routing
 * it back through our provider means the overlay is clipped by the same planes as the body it belongs
 * to. Returning the underlying provider would restore the glow but leave it unclipped — floating at full
 * extent while the body it sits on is half consumed.</p>
 *
 * <h2>Gating</h2>
 * <p>Declared in {@code cataclysm.etf.mixins.json}, whose plugin applies this only when ETF is loaded and its
 * interface has 7.1's shape; ETF 7.2 changed it and gets {@link FormClipVertexConsumerEtf72Mixin} instead (see
 * {@code EtfMixinPlugin}). Without ETF the interface does not exist and this class is never touched.</p>
 */
@Mixin(FormClipVertexConsumer.class)
public abstract class FormClipVertexConsumerEtfMixin implements ETFVertexConsumer {

    @Shadow
    private VertexConsumer delegate;

    @Shadow
    VertexConsumerProvider owner;

    /**
     * The buffer this clipper writes into is the one ETF attached its data to, because
     * {@code FormClipProvider} asks the immediate provider for it on every single call rather than
     * caching — so it is always current, and always the object that knows the answer.
     */
    @Override
    public ETFTexture etf$getETFTexture() {
        return delegate instanceof ETFVertexConsumer etf ? etf.etf$getETFTexture() : null;
    }

    @Override
    public VertexConsumerProvider etf$getProvider() {
        if (owner != null) return owner;
        return delegate instanceof ETFVertexConsumer etf ? etf.etf$getProvider() : null;
    }

    @Override
    public RenderLayer etf$getRenderLayer() {
        return delegate instanceof ETFVertexConsumer etf ? etf.etf$getRenderLayer() : null;
    }

    @Override
    public void etf$initETFVertexConsumer(VertexConsumerProvider provider, RenderLayer layer) {
        if (delegate instanceof ETFVertexConsumer etf) {
            etf.etf$initETFVertexConsumer(provider, layer);
        }
    }
}
