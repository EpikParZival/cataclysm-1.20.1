package parzival.cataclysm.character.build.power.morphing.client.render;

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

    /**
     * The band as a shader pack should see it: identical but for the program it names.
     *
     * <p>A pack does not run vanilla's programs. Iris chooses what replaces each layer's program by which
     * vanilla program the layer asked for, and the entity translucent program becomes the pack's
     * translucent-entity program — which shades a surface: lit by the sun, dim in the shade, dark at night.
     * The band is not a surface, it is the light, and it came out as a grey stripe painted on the body.</p>
     *
     * <p>The eyes program is the one every pack treats as its own light, because it is what a spider's and
     * an enderman's eyes are drawn with. It takes the same vertex format and the same texture, and it
     * draws nothing where the rim texture is transparent, which is everywhere but the lit rows.</p>
     *
     * <p>Kept for shader packs only. Without one, vanilla's eyes program leaves out the directional shading
     * the band has always been drawn with, and the look nobody asked to change would change.</p>
     */
    public static final RenderLayer BAND_SHADER_PACK = RenderLayer.of(
            Cataclysm.MOD_ID + ":morph_transition_band_shader_pack",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS,
            256,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(BAND_TEXTURE, false, false))
                    .transparency(RenderPhase.ADDITIVE_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /** The band's layer for whatever is drawing the world right now. Asked at draw time, never cached. */
    public static RenderLayer band() {
        return parzival.cataclysm.compat.IrisCompat.shaderPackInUse() ? BAND_SHADER_PACK : BAND;
    }

    /**
     * The plate and rays at the seam.
     *
     * <p>Position and colour only: these vertices are written by hand, and their whole appearance is
     * alpha falling across them, so there is nothing to sample.</p>
     *
     * <p><b>Lightning blending, not additive, and that is the bug the earlier god rays had.</b>
     * {@code ADDITIVE_TRANSPARENCY} is {@code ONE, ONE} — it ignores alpha, so every fade written into
     * a vertex drew as solid white. {@code LIGHTNING_TRANSPARENCY} is {@code SRC_ALPHA, ONE}: still
     * adding light, but alpha decides how much. It is what the ender dragon's death rays use. The band
     * gets away with additive because its fade is in its colour, not its alpha.</p>
     *
     * <p>Not depth-sorted: adding light is order-independent.</p>
     *
     * <p>Under a shader pack it is {@link #SEAM_LIGHT_SHADER_PACK} instead; see there.</p>
     */
    public static final RenderLayer SEAM_LIGHT = RenderLayer.of(
            Cataclysm.MOD_ID + ":morph_seam_light",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.TRIANGLES,
            1024,
            false, // no crumbling overlay
            false, // additive is order-independent, so there is nothing to sort
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.LIGHTNING_PROGRAM)
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    // Colour only: light must not occlude the body it is coming off.
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /** Plain white, sampled so a textured program multiplies the vertex colour by one. Vanilla's own. */
    private static final Identifier WHITE_TEXTURE = new Identifier("minecraft", "textures/misc/white.png");

    /**
     * The plate and rays as a shader pack should see them: the eyes program, like the band, instead of
     * lightning.
     *
     * <h2>Why: water behind the rays stopped looking like water</h2>
     * <p>A pack draws more than colour. Its programs also write material data — which surface is water,
     * how far to refract, how reflective — into extra buffers that its final passes read. Iris runs a
     * layer with the pack's program for the vanilla program the layer names, and a pack without a lightning
     * program of its own gets its <b>entity</b> program for it. Solas is one: its entity program writes a
     * material buffer with full alpha, and the layer's additive blending applies to every buffer, so each ray
     * triangle added its material value on top of whatever was behind it — including where the ray itself
     * is faint to invisible. Solas marks water in that same buffer. Behind the rays the water lost its mark,
     * and the final pass drew those pixels as whatever it thought was there: a patch the shape of the rays,
     * as if they were in front of something that was not water.</p>
     *
     * <p>The eyes program is the one packs keep to colour alone — a spider's eyes are light, not a surface
     * with material — and it is what the band already uses. It samples a texture, so this layer carries a
     * white one and the vertices carry the entity format; the fade stays in alpha with lightning blending,
     * exactly as without a pack.</p>
     */
    public static final RenderLayer SEAM_LIGHT_SHADER_PACK = RenderLayer.of(
            Cataclysm.MOD_ID + ":morph_seam_light_shader_pack",
            VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
            VertexFormat.DrawMode.TRIANGLES,
            1024,
            false,
            false,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(RenderPhase.EYES_PROGRAM)
                    .texture(new RenderPhase.Texture(WHITE_TEXTURE, false, false))
                    .transparency(RenderPhase.LIGHTNING_TRANSPARENCY)
                    .cull(RenderPhase.DISABLE_CULLING)
                    .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                    .writeMaskState(RenderPhase.COLOR_MASK)
                    .build(false));

    /** The plate and rays' layer for whatever is drawing the world right now. Asked at draw time. */
    public static RenderLayer seamLight() {
        return parzival.cataclysm.compat.IrisCompat.shaderPackInUse() ? SEAM_LIGHT_SHADER_PACK : SEAM_LIGHT;
    }

    /**
     * One plate or ray vertex, already in camera space, written so that either seam layer takes it.
     *
     * <p>Through the full entity overload: a buffer in {@link #SEAM_LIGHT}'s position-and-colour format
     * skips the attributes it does not have, and one in the shader-pack layer's format gets all of them.
     * The texture coordinates only need to land somewhere on a white texture; they follow the position
     * so no triangle has all three the same, which a pack's tangent maths would divide by.</p>
     */
    /** The seam light's colour for the change being drawn; see {@link #seamVertex}. */
    private static float[] seamColour = {1.0F, 1.0F, 1.0F};

    public static void seamColour(float[] rgb) {
        seamColour = rgb;
    }

    public static void seamVertex(net.minecraft.client.render.VertexConsumer out,
                                  float x, float y, float z, float alpha) {
        // The rays and the plate take their own colour: the lightRayColor of the change's look, which
        // MorphSeamLight sets before it draws. Read here rather than passed down: every vertex of both
        // goes through this one call, so the whole soft half of the effect is tinted without any of it
        // having to know about colour.
        float[] colour = seamColour;

        out.vertex(x, y, z,
                colour[0], colour[1], colour[2], alpha,
                x * 0.5F, y * 0.5F,
                net.minecraft.client.render.OverlayTexture.DEFAULT_UV,
                net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                0.0F, 1.0F, 0.0F);
    }

    private MorphTransitionRenderTypes() {
    }
}
