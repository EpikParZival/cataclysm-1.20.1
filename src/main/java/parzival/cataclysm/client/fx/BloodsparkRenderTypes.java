package parzival.cataclysm.client.fx;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.client.render.EntityFormatVertexConsumer;
import parzival.cataclysm.compat.IrisCompat;

/**
 * Render layer for the Bloodspark Rod's lightning arcs.
 *
 * <p>Unlike the hurling tip trail — which is <b>translucent</b> because a white
 * streak drawn additively is nearly invisible against daylight — lightning is an
 * emissive thing, so <b>additive</b> blending is the physically right choice here:
 * overlapping layers pile up into a hot white core exactly the way a real arc
 * looks, and the glow brightens whatever it is drawn over.</p>
 *
 * <p>Vertex format and shader match the trail's (see changelog #28): the vanilla
 * {@code position_color_tex_lightmap} program is just
 * {@code texture * vertexColor * ColorModulator} with an alpha discard at 0.1 —
 * no fog, no lightmap sample — so the arc's colour is exactly what we feed it.</p>
 */
public final class BloodsparkRenderTypes {

    /**
     * White, with alpha falling off across U — and Lodestone maps U across the
     * ribbon's <i>width</i>, so this reads as a soft-edged glowing filament rather
     * than a hard-edged strip.
     */
    public static final Identifier ARC_TEXTURE =
            new Identifier(Cataclysm.MOD_ID, "textures/vfx/bloodspark_arc.png");

    public static final RenderLayer ARC = RenderLayer.of(
            Cataclysm.MOD_ID + ":bloodspark_arc",
            VertexFormats.POSITION_COLOR_TEXTURE_LIGHT,
            VertexFormat.DrawMode.QUADS,
            256,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.POSITION_COLOR_TEXTURE_LIGHTMAP_PROGRAM)
                    .texture(new RenderPhase.Texture(ARC_TEXTURE, false, false))
                    .transparency(RenderPhase.ADDITIVE_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    // Colour only — an arc must not write depth and occlude its own
                    // overlapping layers.
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /**
     * The arc under a shader pack, on the eyes program — for the reason the hurling trail has one: Iris does
     * not replace {@code position_color_tex_lightmap} and blocks colour writes from programs it does not
     * replace, so the arc drew nothing. See {@link EntityFormatVertexConsumer}.
     *
     * <p>Complementary's light program brightens purples and reds on purpose (it is tuned for enderman
     * eyes), so the arc comes out hotter there than without a pack.</p>
     */
    public static final RenderLayer ARC_SHADER_PACK = RenderLayer.of(
            Cataclysm.MOD_ID + ":bloodspark_arc_shader_pack",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,
            256,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(ARC_TEXTURE, false, false))
                    .transparency(RenderPhase.ADDITIVE_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /** The arc's layer for whatever is drawing the world right now. */
    public static RenderLayer arc() {
        return IrisCompat.shaderPackInUse() ? ARC_SHADER_PACK : ARC;
    }

    /** A buffer for {@code layer} that takes Lodestone's position-colour-texture-light writes either way. */
    public static VertexConsumer buffer(VertexConsumerProvider consumers, RenderLayer layer) {
        VertexConsumer buffer = consumers.getBuffer(layer);
        return layer == ARC_SHADER_PACK ? new EntityFormatVertexConsumer(buffer) : buffer;
    }

    private BloodsparkRenderTypes() {
    }
}
