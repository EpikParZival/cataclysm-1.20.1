package parzival.cataclysm.mixin.character.build.power.morphing.client;

import java.lang.reflect.Method;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import parzival.cataclysm.character.build.power.morphing.client.render.FormClipVertexConsumer;
import traben.entity_texture_features.features.texture_handlers.ETFTexture;
import traben.entity_texture_features.utils.ETFVertexConsumer;
import traben.entity_texture_features.utils.URenderTypeToVertexConsumer;

/**
 * {@link FormClipVertexConsumerEtfMixin}'s fix for ETF 7.2 and newer: the transformation's clipping vertex
 * consumer carries ETF's marker interface, so ETF draws a skin's emissive layer through it, clipped like the body.
 *
 * <h2>What 7.2 changed</h2>
 * <p>ETF still draws the emissive overlay from {@code ModelPart.render}, still only for a consumer that is an
 * {@code ETFVertexConsumer}, but the provider it asks for is its own {@code URenderTypeToVertexConsumer} now (a
 * class around a {@code VertexConsumerProvider}), not Minecraft's:</p>
 *
 * <pre>
 * if (ETFState.isStateActive() &amp;&amp; consumer instanceof ETFVertexConsumer etf) {
 *     ETFTexture t = etf.etf$getETFTexture();
 *     URenderTypeToVertexConsumer p = etf.etf$getProvider();
 *     if (renderEmissive(t, p, ...) | renderEnchanted(t, p, ...)) p.getBuffer(etf.etf$getRenderLayer());
 * }
 * </pre>
 *
 * <p>So {@link #etf$getProvider} wraps <b>our</b> provider ({@code FormClipProvider}, the {@code owner}), for the
 * same reason as on 7.1: the emissive buffer is then fetched back through it and clipped by the same planes as the
 * body it belongs to.</p>
 *
 * <h2>Why plain methods, not {@code implements}</h2>
 * <p>Only one stub of {@code ETFVertexConsumer} can be compiled against, and it is 7.1's, which the 7.1 mixin
 * implements. This one declares the four methods with 7.2's signatures as plain methods, and
 * {@code EtfMixinPlugin.postApply} adds the interface to the class, so ETF's {@code instanceof} passes and its
 * calls find them by name and descriptor. The plugin applies this mixin only when ETF's interface has exactly
 * this shape (read from its bytes), the 7.1 one only when it has 7.1's, and neither otherwise.</p>
 *
 * <p>The two calls whose signatures changed are made to the buffer underneath by reflection: they are rare (a
 * clipper with no owner is the render warm-up's; ETF initialises the buffer it returned, not our wrapper), and
 * 7.1's stub cannot name them.</p>
 */
@Mixin(FormClipVertexConsumer.class)
public abstract class FormClipVertexConsumerEtf72Mixin {

    @Shadow
    private VertexConsumer delegate;

    @Shadow
    VertexConsumerProvider owner;

    /** ETF's wrapper around {@link #owner}, made once per clipper rather than per model part. */
    @Unique
    private URenderTypeToVertexConsumer cataclysm$etfProvider;

    public ETFTexture etf$getETFTexture() {
        return delegate instanceof ETFVertexConsumer etf ? etf.etf$getETFTexture() : null;
    }

    public URenderTypeToVertexConsumer etf$getProvider() {
        if (owner != null) {
            if (cataclysm$etfProvider == null || cataclysm$etfProvider.delegate != owner) {
                cataclysm$etfProvider = new URenderTypeToVertexConsumer(owner);
            }
            return cataclysm$etfProvider;
        }
        if (!(delegate instanceof ETFVertexConsumer)) return null;
        Object provider = cataclysm$call(delegate, "etf$getProvider", new Class<?>[0]);
        return provider instanceof URenderTypeToVertexConsumer etfProvider ? etfProvider : null;
    }

    public RenderLayer etf$getRenderLayer() {
        return delegate instanceof ETFVertexConsumer etf ? etf.etf$getRenderLayer() : null;
    }

    public void etf$initETFVertexConsumer(URenderTypeToVertexConsumer provider, RenderLayer layer) {
        if (delegate instanceof ETFVertexConsumer) {
            cataclysm$call(delegate, "etf$initETFVertexConsumer",
                    new Class<?>[] {URenderTypeToVertexConsumer.class, RenderLayer.class}, provider, layer);
        }
    }

    /** A method of ETF's interface on the buffer underneath, by name; null when it cannot be called. */
    @Unique
    private static Object cataclysm$call(Object target, String name, Class<?>[] types, Object... args) {
        try {
            Method method = target.getClass().getMethod(name, types);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException | RuntimeException unusable) {
            return null;
        }
    }
}
