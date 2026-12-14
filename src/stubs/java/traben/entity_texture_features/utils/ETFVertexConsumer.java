package traben.entity_texture_features.utils;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import traben.entity_texture_features.features.texture_handlers.ETFTexture;

/**
 * COMPILE-TIME STUB of ETF's marker interface. Not shipped: the stubs are a compile-only source set, so at
 * runtime this is ETF's own interface and nothing else.
 *
 * <p><b>The signatures must match ETF 7.1's exactly</b> (7.2 changed two of them; its mixin declares those
 * itself, see {@code FormClipVertexConsumerEtf72Mixin}). They are declared here in Yarn names, which the
 * build remaps to the intermediary names ETF's published jar uses — {@code VertexConsumerProvider}
 * becomes {@code class_4597}, {@code RenderLayer} becomes {@code class_1921} — so the implementing
 * mixin genuinely satisfies ETF's interface rather than merely resembling it.</p>
 *
 * <p>ETF mixes this into {@code BufferBuilder} and then tests {@code consumer instanceof
 * ETFVertexConsumer} before drawing any emissive overlay. A wrapper that does not carry it silently
 * turns that feature off.</p>
 */
public interface ETFVertexConsumer {

    ETFTexture etf$getETFTexture();

    VertexConsumerProvider etf$getProvider();

    RenderLayer etf$getRenderLayer();

    void etf$initETFVertexConsumer(VertexConsumerProvider provider, RenderLayer layer);
}
