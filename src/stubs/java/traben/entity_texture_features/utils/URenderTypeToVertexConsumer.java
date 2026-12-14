package traben.entity_texture_features.utils;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;

/**
 * COMPILE-TIME STUB of ETF 7.2's provider type. Not shipped: the stubs are a compile-only source set, so at
 * runtime this is ETF's own class and nothing else, and only where ETF 7.2 or newer is installed.
 *
 * <p>ETF 7.2 hands a vertex consumer's provider around as this rather than as Minecraft's
 * {@code VertexConsumerProvider}: {@code ETFVertexConsumer.etf$getProvider()} returns one, and the emissive
 * overlay is drawn into {@code getBuffer} of it. The members are declared in Yarn names, which the build remaps
 * to the intermediary ones ETF's jar uses ({@code class_4597}, {@code class_1921}, {@code class_4588}), so they
 * must match ETF's exactly. See {@code FormClipVertexConsumerEtf72Mixin}.</p>
 */
public class URenderTypeToVertexConsumer {

    public final VertexConsumerProvider delegate;

    public URenderTypeToVertexConsumer(VertexConsumerProvider delegate) {
        this.delegate = delegate;
    }

    public VertexConsumer getBuffer(RenderLayer layer) {
        return delegate.getBuffer(layer);
    }
}
