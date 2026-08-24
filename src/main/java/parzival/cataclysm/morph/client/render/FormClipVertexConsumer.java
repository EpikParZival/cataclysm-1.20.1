package parzival.cataclysm.morph.client.render;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Cuts a form's model off at a height, by clipping its polygons.
 *
 * <h2>Why the geometry and not the alpha</h2>
 * <p>A hard cut cannot be done with a vertex alpha. Both {@code rendertype_entity_cutout} and
 * {@code rendertype_entity_translucent} open with:</p>
 * <pre>
 *   vec4 color = texture(Sampler0, texCoord0);
 *   if (color.a &lt; 0.1) discard;
 *   color *= vertexColor * ColorModulator;
 * </pre>
 * <p>The discard tests the <b>texture's</b> alpha, <em>before</em> {@code vertexColor} is applied, so
 * nothing carried on a vertex can remove a skin fragment. The first attempt fell back to fading the
 * form out on a translucent layer instead, and it looked exactly like what it was — you could see
 * through a body into its own inside, and through both bodies into the world.</p>
 *
 * <p>But the alpha was never the only lever. This consumer sees <b>every vertex of every quad</b>,
 * which means it can move them: a face that crosses the cut is trimmed to it, and one entirely past
 * it is dropped. The result is genuinely opaque, has no blending to see through, and cuts a
 * player's arms off at the rim instead of leaving them poking out of the zombie underneath.</p>
 *
 * <h2>Sutherland–Hodgman, and why a quad can come back a pentagon</h2>
 * <p>Clipping a convex polygon against a half-space is the textbook algorithm: walk the edges, keep
 * the vertices that are inside, and emit an intersection wherever an edge crosses the boundary.
 * A four-sided face cut by a plane can come back with three, four or five vertices — five when the
 * cut clips a single corner off a face that is rotated relative to it, which happens constantly on
 * a swinging limb. Anything above four is fanned back into quads on the way out.</p>
 *
 * <p>Positions are interpolated in <b>view space</b> and classified in <b>entity space</b>. That is
 * safe rather than sloppy: the two differ by an affine transform, so a straight line in one is a
 * straight line in the other and the crossing point is the same point either way.</p>
 */
public final class FormClipVertexConsumer implements VertexConsumer {

    /** One half-space: keep the side of {@code limit} that {@code keepAbove} names. */
    public record Plane(float limit, boolean keepAbove) {

        boolean contains(float height) {
            return keepAbove ? height >= limit : height <= limit;
        }

        /** Where the segment from {@code a} to {@code b} crosses this plane, as a fraction. */
        float crossing(float a, float b) {
            float span = b - a;
            if (Math.abs(span) < 1.0e-6F) return 0.0F;
            return (limit - a) / span;
        }
    }

    /** Everything the fat vertex overload carries, plus the height it was classified by. */
    private static final class Vertex {
        float x, y, z, height;
        float r, g, b, a;
        float u, v;
        int overlay, light;
        float nx, ny, nz;

        void set(Vertex other) {
            x = other.x; y = other.y; z = other.z; height = other.height;
            r = other.r; g = other.g; b = other.b; a = other.a;
            u = other.u; v = other.v;
            overlay = other.overlay; light = other.light;
            nx = other.nx; ny = other.ny; nz = other.nz;
        }

        void lerp(Vertex from, Vertex to, float t) {
            x = from.x + (to.x - from.x) * t;
            y = from.y + (to.y - from.y) * t;
            z = from.z + (to.z - from.z) * t;
            height = from.height + (to.height - from.height) * t;
            r = from.r + (to.r - from.r) * t;
            g = from.g + (to.g - from.g) * t;
            b = from.b + (to.b - from.b) * t;
            a = from.a + (to.a - from.a) * t;
            u = from.u + (to.u - from.u) * t;
            v = from.v + (to.v - from.v) * t;
            // Both are per-part constants in practice; taking one end avoids unpacking two
            // packed shorts to interpolate a value that does not vary across the face.
            overlay = from.overlay;
            light = from.light;
            nx = from.nx; ny = from.ny; nz = from.nz;
        }
    }

    /** A quad clipped by two planes tops out at six vertices; eight is headroom. */
    private static final int MAX_VERTICES = 8;

    /**
     * Not final: re-pointed on every {@code getBuffer}, because the buffer behind a layer is not
     * stable. See {@code FormClipProvider#getBuffer}.
     */
    private VertexConsumer delegate;

    private final Matrix4f toEntitySpace;
    private final Plane[] planes;

    private final Vertex[] quad = new Vertex[4];
    private int filled;

    private Vertex[] polygon = new Vertex[MAX_VERTICES];
    private Vertex[] scratch = new Vertex[MAX_VERTICES];

    /** The vertex being assembled by the chained builder path. */
    private final Vertex pending = new Vertex();

    /**
     * The provider this clipper was handed out by.
     *
     * <p>Only read by the ETF compatibility mixin, which reports it as ETF's provider so that the
     * emissive overlay ETF draws is fetched back through here and clipped exactly like the body it
     * belongs to. Reporting the underlying immediate provider instead would work, but would leave the
     * glow unclipped and floating outside the form it came from.</p>
     */
    VertexConsumerProvider owner;

    public FormClipVertexConsumer(VertexConsumer delegate, Matrix4f toEntitySpace, Plane... planes) {
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.planes = planes;

        for (int i = 0; i < 4; i++) quad[i] = new Vertex();
        for (int i = 0; i < MAX_VERTICES; i++) {
            polygon[i] = new Vertex();
            scratch[i] = new Vertex();
        }
    }

    /**
     * How many vertices of the current quad are buffered but not yet emitted.
     *
     * <p>Should always be zero once a model has finished: every cuboid emits whole quads. A
     * non-zero count means something fed this consumer a vertex count that is not a multiple of
     * four, and everything drawn after that point is shifted — which is exactly what a piece of
     * armour disappearing looks like.</p>
     */
    public int bufferedVertices() {
        return filled;
    }

    /**
     * How many vertices this clipper was handed, and how many it passed on.
     *
     * <p>Diagnostic only, and the measurement that four wrong theories about the transformation were
     * missing. It separates two failures that look identical on screen: geometry that <b>never
     * arrives</b> — a model the renderer did not draw at all — from geometry that arrives and is
     * <b>thrown away here</b>. Every guess so far assumed one without checking which.</p>
     */
    public int verticesIn() {
        return verticesIn;
    }

    public int verticesOut() {
        return verticesOut;
    }

    private int verticesIn;
    private int verticesOut;

    /**
     * Points this clipper at the buffer currently backing its layer.
     *
     * <p>Called every time the layer is asked for. The clipper is kept across those asks because it
     * may be holding a partly assembled quad, but the buffer it writes into must not be.</p>
     */
    void retarget(VertexConsumer buffer) {
        this.delegate = buffer;
    }

    /** The overload {@code ModelPart$Cuboid} actually uses. */
    @Override
    public void vertex(float x, float y, float z,
                       float r, float g, float b, float a,
                       float u, float v,
                       int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        verticesIn++;

        Vertex target = quad[filled];
        target.x = x; target.y = y; target.z = z;
        target.height = heightOf(x, y, z);
        target.r = r; target.g = g; target.b = b; target.a = a;
        target.u = u; target.v = v;
        target.overlay = overlay; target.light = light;
        target.nx = normalX; target.ny = normalY; target.nz = normalZ;

        if (++filled == 4) {
            clipAndEmit();
            filled = 0;
        }
    }

    private float heightOf(float x, float y, float z) {
        return toEntitySpace.transform(new Vector4f(x, y, z, 1.0F)).y();
    }

    private void clipAndEmit() {
        int count = 4;
        for (int i = 0; i < 4; i++) polygon[i].set(quad[i]);

        for (Plane plane : planes) {
            count = clip(plane, count);
            if (count < 3) return;
        }

        // Fanned rather than emitted directly, because the draw mode is QUADS and a clipped face
        // can have five or six corners. A triangle goes out as a quad with its last vertex
        // repeated, which rasterises to the same triangle.
        for (int i = 1; i + 1 < count; i += 2) {
            boolean hasFourth = i + 2 < count;
            emit(polygon[0]);
            emit(polygon[i]);
            emit(polygon[i + 1]);
            emit(hasFourth ? polygon[i + 2] : polygon[i + 1]);
        }
    }

    /** Sutherland–Hodgman against one half-space. Returns the new vertex count. */
    private int clip(Plane plane, int count) {
        int out = 0;

        for (int i = 0; i < count; i++) {
            Vertex current = polygon[i];
            Vertex next = polygon[(i + 1) % count];

            boolean currentIn = plane.contains(current.height);
            boolean nextIn = plane.contains(next.height);

            if (currentIn) {
                scratch[out++].set(current);
            }

            if (currentIn != nextIn && out < MAX_VERTICES) {
                scratch[out++].lerp(current, next, plane.crossing(current.height, next.height));
            }

            if (out >= MAX_VERTICES) break;
        }

        Vertex[] swap = polygon;
        polygon = scratch;
        scratch = swap;
        return out;
    }

    private void emit(Vertex vertex) {
        verticesOut++;
        delegate.vertex(vertex.x, vertex.y, vertex.z,
                vertex.r, vertex.g, vertex.b, vertex.a,
                vertex.u, vertex.v,
                vertex.overlay, vertex.light,
                vertex.nx, vertex.ny, vertex.nz);
    }

    // -------------------------------------------------------------------------
    // The chained builder path, for renderers that assemble vertices by hand
    // -------------------------------------------------------------------------

    @Override
    public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
        Vector4f transformed = matrix.transform(new Vector4f(x, y, z, 1.0F));
        return vertex(transformed.x(), transformed.y(), transformed.z());
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        pending.x = (float) x;
        pending.y = (float) y;
        pending.z = (float) z;
        pending.height = heightOf(pending.x, pending.y, pending.z);
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        pending.r = r / 255.0F;
        pending.g = g / 255.0F;
        pending.b = b / 255.0F;
        pending.a = a / 255.0F;
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        pending.u = u;
        pending.v = v;
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        pending.overlay = u | (v << 16);
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        pending.light = u | (v << 16);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        pending.nx = x;
        pending.ny = y;
        pending.nz = z;
        return this;
    }

    @Override
    public void next() {
        vertex(pending.x, pending.y, pending.z,
                pending.r, pending.g, pending.b, pending.a,
                pending.u, pending.v,
                pending.overlay, pending.light,
                pending.nx, pending.ny, pending.nz);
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
