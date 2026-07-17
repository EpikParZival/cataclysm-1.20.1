package parzival.cataclysm.hurling.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Render layer for the weapon tip trails.
 *
 * <p>This is a plain vanilla {@link RenderLayer}, drawn <b>immediately</b> through
 * the entity's own {@code VertexConsumerProvider} (see {@link HurlingTrailManager}),
 * <b>not</b> through Lodestone's deferred VFX buffer. That distinction is the whole
 * reason the trail used to render as a solid black ribbon:</p>
 *
 * <ul>
 *   <li>The shader is vanilla {@code position_color_tex_lightmap}, whose fragment
 *       stage is just {@code texture * vertexColor * ColorModulator} with an alpha
 *       discard at {@code 0.1} — no lightmap sample, no fog. So the output colour is
 *       entirely {@code vertexColor * ColorModulator}.</li>
 *   <li>{@code ColorModulator} is the global {@code RenderSystem} shader colour.
 *       Lodestone's deferred flush ({@code RenderHandler.endBatches}) never resets it
 *       (its own effects use an {@code ExtendedShaderInstance} that carries colour in
 *       private uniforms), so a vanilla shader drawn in that pass inherited a stale
 *       black {@code ColorModulator} → white texture × white vertex colour × black =
 *       an opaque black ribbon.</li>
 *   <li>Drawing in the entity's immediate buffer instead means the flush happens in
 *       the normal entity pass, where {@code ColorModulator} is {@code (1,1,1,1)}.</li>
 * </ul>
 *
 * <p>Lodestone's own {@code LODESTONE_TEXTURE} shader was avoided for a second
 * reason: its default fog uniforms in this context are {@code FogStart=0},
 * {@code FogEnd=1}, {@code FogColor=(0,0,0,0)}, so anything past one block from the
 * camera fogs fully to transparent black — the original "fades to black" report.</p>
 */
public final class HurlingTrailRenderTypes {
    public static final Identifier TRAIL_TEXTURE = new Identifier(Cataclysm.MOD_ID, "textures/vfx/hurling_trail.png");

    public static final RenderLayer TRAIL = RenderLayer.of(
            Cataclysm.MOD_ID + ":hurling_trail",
            VertexFormats.POSITION_COLOR_TEXTURE_LIGHT,
            VertexFormat.DrawMode.QUADS,
            256,
            false, // no crumbling overlay
            false, // not depth-sorted as translucent; a single connected strip needs no per-quad sort
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.POSITION_COLOR_TEXTURE_LIGHTMAP_PROGRAM)
                    .texture(new RenderPhase.Texture(TRAIL_TEXTURE, false, false))
                    // Standard alpha blending. Additive was tried and rejected: it
                    // adds light to the background and is invisible in daylight.
                    .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    // Bound but unused by this shader (it never samples the lightmap);
                    // harmless and keeps the UV2 attribute the format carries fed.
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    // Colour only: the trail should not write depth and occlude itself.
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private HurlingTrailRenderTypes() {
    }
}
