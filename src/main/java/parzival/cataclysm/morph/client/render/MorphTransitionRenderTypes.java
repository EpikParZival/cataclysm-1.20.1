package parzival.cataclysm.morph.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Render layer for the transformation band.
 *
 * <p>A plain vanilla {@link RenderLayer} drawn through the world's immediate buffer, exactly like
 * {@code HurlingTrailRenderTypes.TRAIL} — so it needs no {@code RenderHandler.addRenderType}
 * registration and never touches Lodestone's deferred pass, where a vanilla shader inherits a stale
 * black {@code ColorModulator} and comes out opaque black (changelog #28).</p>
 *
 * <h2>Additive here, unlike the trail</h2>
 * <p>The hurling trail had to be translucent because additive adds light to the background and is
 * all but invisible in daylight — a streak of cut air is not a light source. This is the opposite
 * case: the band <em>is</em> a light source, and the nested rims are supposed to pile up into a hot
 * centre the way the bloodspark arcs do. Same conclusion as
 * {@code BloodsparkRenderTypes.ARC}, for the same reason.</p>
 *
 * <h2>No depth write, and that is deliberate</h2>
 * <p>{@code COLOR_MASK} keeps the band from writing depth, so it can be drawn after the body
 * without occluding anything and without the two rims fighting each other where they overlap. It
 * is the same choice vanilla makes for {@code RenderLayer.getEyes}, which is the closest thing in
 * the game to what this is.</p>
 *
 * <p>Culling is off because the band is a shell seen from both sides: a viewer standing inside a
 * ghast morph's band should still see it.</p>
 */
public final class MorphTransitionRenderTypes {

    /**
     * The rim lookup: V is height relative to the rim, U is noise around the body.
     *
     * <p>The skin's own UVs never reach it — {@code BandVertexConsumer} replaces every one — so this
     * is not sampled as artwork but as a <b>function</b>. It carries the two lit rows that become
     * the hard edge, and the greys that give the band some texture.</p>
     *
     * <p>Sampled with <b>blur off</b>, which is the whole point: nearest-neighbour filtering keeps
     * a two-row band exactly two model pixels tall on any face, at any size, where a per-vertex
     * brightness could only ever have been a gradient.</p>
     */
    public static final Identifier BAND_TEXTURE =
            new Identifier(Cataclysm.MOD_ID, "textures/vfx/morph_transition_rim.png");

    public static final RenderLayer BAND = RenderLayer.of(
            Cataclysm.MOD_ID + ":morph_transition_band",
            // The model's own format: the band is drawn by real entity renderers, which emit
            // overlay and normal attributes whether this layer reads them or not.
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,
            256,
            false, // no crumbling overlay
            true,  // translucent: the band's own faces need sorting against each other
            RenderLayer.MultiPhaseParameters.builder()
                    // The entity translucent program, because the geometry arriving here is an
                    // entity model in the entity vertex format — not the flat strip the hurling
                    // trail feeds its position_color_tex_lightmap shader.
                    .program(RenderPhase.ENTITY_TRANSLUCENT_PROGRAM)
                    .texture(new RenderPhase.Texture(BAND_TEXTURE, false, false))
                    .transparency(RenderPhase.ADDITIVE_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    // Bound but never sampled by this shader; keeps the format's UV2 attribute fed.
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    private MorphTransitionRenderTypes() {
    }
}
