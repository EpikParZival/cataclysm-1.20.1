package parzival.cataclysm.morph.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Redirects a model's vertices at one rim of the transformation, by rewriting their UVs.
 *
 * <p>The form's own model is drawn again through this consumer: every vertex keeps its position, so
 * the glow is exactly the silhouette of whatever is being worn, and its <b>texture coordinates</b>
 * are replaced with a lookup on how high that vertex sits relative to the rim.</p>
 *
 * <h2>The edge lives in the texture, because vertex colour can never be hard</h2>
 * <p>The first working version computed a brightness per vertex and let it fall off with distance
 * from the rim. It produced a soft glow that could not be sharpened by any amount of tuning, and
 * the reason is structural: <b>vertex attributes are interpolated across a face.</b> A value set at
 * two corners of a quad is necessarily a gradient between them, so a two-pixel line simply cannot
 * be expressed that way — the model's vertices are eight texels apart and there is nothing in
 * between to hold the edge.</p>
 *
 * <p>Texture sampling is the opposite: it happens <b>per fragment</b>, and with nearest-neighbour
 * filtering a sharp row in the texture stays a sharp row on the model however large the face is. So
 * the vertex now carries only a <em>coordinate</em>, and the texture decides what is lit. The
 * interpolation that ruined the brightness is exactly what makes this correct — height varies
 * linearly across a flat face, so a linearly interpolated V is the true height at every fragment.</p>
 *
 * <h2>One rim per pass, so the lookup stays linear</h2>
 * <p>Each instance handles a single rim. Encoding "distance to whichever rim is nearer" in one pass
 * would put a kink in the function, and interpolation across a kink is wrong — early in the
 * transformation, when both rims are still close to the waist, a tall face spanning both would
 * light up along its whole length. Two passes keep V a straight linear function of height, which is
 * the only form interpolation reproduces exactly.</p>
 *
 * <p>Being additive, the two passes simply sum where they overlap.</p>
 */
public final class BandVertexConsumer implements VertexConsumer {

    /** A sixteenth of a block — one texel on a standard model. */
    public static final float TEXEL = 1.0F / 16.0F;

    /**
     * Height range the texture's V axis spans, in blocks.
     *
     * <p>Four blocks over the texture's 64 rows puts <b>one row on one model pixel</b>, which is
     * what makes the lit band exactly as many pixels tall as it has lit rows. It is also wide
     * enough to cover any ordinary form, so vertices rarely clamp — and where they do, they clamp
     * to a transparent edge row, which is the same nothing they would have contributed anyway.</p>
     */
    public static final float BASE_WINDOW = 4.0F;

    /**
     * The height range this pass's V axis spans, in blocks — {@link #BASE_WINDOW} scaled by how big
     * the form is.
     *
     * <p>Fixed at four blocks originally, which put one texture row on one model pixel and made the
     * lit band exactly as many pixels tall as it has lit rows. That is right for a player and wrong
     * for a giant: its renderer scales an ordinary zombie model by six, so a band measured in
     * <em>world</em> blocks comes out six times thinner relative to the body it is crossing, and a
     * two-pixel rim all but vanishes. Scaling the window with the form keeps the rim the same
     * fraction of whatever it is drawn on.</p>
     */
    private final float window;

    private final VertexConsumer delegate;

    /** Cancels the view transform and the entity's translation, leaving height above the feet. */
    private final Matrix4f toEntitySpace;

    /** This pass's rim, in blocks above the body's feet, already quantised by the caller. */
    private final float rim;

    private final float red;
    private final float green;
    private final float blue;

    /** UV for the vertex currently being written, for the chained path only. */
    private float currentU;
    private float currentV;

    public BandVertexConsumer(VertexConsumer delegate, Matrix4f toEntitySpace, float rim,
                              float window, float red, float green, float blue) {
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.rim = rim;
        this.window = window;
        this.red = red;
        this.green = green;
        this.blue = blue;
    }

    /**
     * The overload {@code ModelPart$Cuboid} actually uses — and therefore the one that matters.
     *
     * <p>A wrapper that overrides only the chained builder form is never called by a model at all:
     * {@code renderCuboid} emits through this single fourteen-argument method, one interface call
     * per vertex rather than seven. Getting that wrong renders the whole body untouched, carrying
     * its own colours, which looks exactly like the effect doing nothing.</p>
     */
    @Override
    public void vertex(float x, float y, float z,
                       float r, float g, float b, float a,
                       float u, float v,
                       int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        computeUv(x, y, z);

        delegate.vertex(x, y, z,
                red, green, blue, 1.0F,
                currentU, currentV,
                OverlayTexture.DEFAULT_UV, 0xF000F0,
                normalX, normalY, normalZ);
    }

    /**
     * Overridden because vanilla's default transforms the point and forwards to the {@code double}
     * overload, throwing the matrix away before the height can be read out of it.
     */
    @Override
    public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
        Vector4f transformed = matrix.transform(new Vector4f(x, y, z, 1.0F));
        return vertex(transformed.x(), transformed.y(), transformed.z());
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        computeUv((float) x, (float) y, (float) z);
        return delegate.vertex(x, y, z);
    }

    /**
     * Maps a vertex to the rim texture.
     *
     * <p>V is height relative to this pass's rim, so {@code v = 0.5} is the rim itself. U spreads
     * the noise horizontally across the body — deliberately not a repeating coordinate, because a
     * value that wraps produces a seam where interpolation runs backwards through the whole
     * texture between two adjacent vertices.</p>
     */
    private void computeUv(float viewX, float viewY, float viewZ) {
        Vector4f local = toEntitySpace.transform(new Vector4f(viewX, viewY, viewZ, 1.0F));

        currentV = MathHelper.clamp((local.y() - rim) / window + 0.5F, 0.0F, 1.0F);
        currentU = MathHelper.clamp((local.x() + 1.0F) * 0.5F, 0.0F, 1.0F);
    }

    /** The model's own colour is discarded: the band is its own light, not a tint of the skin. */
    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        return delegate.color(red, green, blue, 1.0F);
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        return delegate.texture(currentU, currentV);
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        // The hurt flash and the creeper flash have no business tinting this.
        return delegate.overlay(OverlayTexture.DEFAULT_UV);
    }

    @Override
    public VertexConsumer light(int u, int v) {
        return delegate.light(0xF0, 0xF0);
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        return delegate.normal(x, y, z);
    }

    @Override
    public void next() {
        delegate.next();
    }

    @Override
    public void fixedColor(int r, int g, int b, int a) {
        delegate.fixedColor(r, g, b, a);
    }

    @Override
    public void unfixColor() {
        delegate.unfixColor();
    }
}
