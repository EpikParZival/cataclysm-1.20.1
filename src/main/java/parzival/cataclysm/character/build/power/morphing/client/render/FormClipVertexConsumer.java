package parzival.cataclysm.character.build.power.morphing.client.render;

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
 *
 * <h2>Sway: the plane is still flat, the height is what bends</h2>
 * <p>Clipping against a curved surface is a genuinely hard problem; clipping against a flat one is the
 * algorithm above. So each plane stays flat and, at the moment it is tested, every vertex reports a
 * height of {@code y} minus that plane's own offset at the vertex's angle — a level cut through those
 * heights is a curved cut through the real ones, and every crossing and interpolation downstream is
 * untouched. The offset is per plane rather than per vertex, which is what lets the two rims of one
 * pass carry different shapes.</p>
 */
public final class FormClipVertexConsumer implements VertexConsumer {

    /**
     * One half-space: keep the side of {@code limit} that {@code keepAbove} names, along a rim of the
     * given shape.
     */
    public record Plane(float limit, boolean keepAbove, MorphSway.Rim rim) {

        /** A level cut, for callers that have no shape to give. */
        public Plane(float limit, boolean keepAbove) {
            this(limit, keepAbove, MorphSway.Rim.FLAT);
        }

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

    /** Everything the fat vertex overload carries, plus where it sits in the body's own space. */
    private static final class Vertex {
        float x, y, z;
        /** Position in entity space: height above the feet, and the horizontal footprint. */
        float ex, ey, ez;
        /**
         * The point whose angle this vertex's offset is taken at. Its own position when smooth; the
         * centre of its cell when pixelated, so every corner of a cell agrees and the cut across it is
         * one flat step.
         */
        float ox, oy, oz;
        /** Scratch: this vertex's height as the plane currently being tested sees it. */
        float height;
        float r, g, b, a;
        float u, v;
        int overlay, light;
        float nx, ny, nz;

        void set(Vertex other) {
            x = other.x; y = other.y; z = other.z;
            ex = other.ex; ey = other.ey; ez = other.ez;
            ox = other.ox; oy = other.oy; oz = other.oz;
            height = other.height;
            r = other.r; g = other.g; b = other.b; a = other.a;
            u = other.u; v = other.v;
            overlay = other.overlay; light = other.light;
            nx = other.nx; ny = other.ny; nz = other.nz;
        }

        void lerp(Vertex from, Vertex to, float t) {
            x = from.x + (to.x - from.x) * t;
            y = from.y + (to.y - from.y) * t;
            z = from.z + (to.z - from.z) * t;
            ex = from.ex + (to.ex - from.ex) * t;
            ey = from.ey + (to.ey - from.ey) * t;
            ez = from.ez + (to.ez - from.ez) * t;
            // Interpolated as a point, never as an angle: an angle wraps, and the midpoint of two
            // angles either side of the wrap is on the far side of the body.
            ox = from.ox + (to.ox - from.ox) * t;
            oy = from.oy + (to.oy - from.oy) * t;
            oz = from.oz + (to.oz - from.oz) * t;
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
    private final float m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32;

    /**
     * The regions this pass keeps, as an <b>or of ands</b>: a face is emitted once per group, clipped
     * to that group's planes.
     *
     * <p>One group is the ordinary case — the slab between two rims. Two is what lets the departing
     * form's <em>outside</em> of that slab be drawn in a single walk of the body: "outside a slab" is
     * not convex and cannot be one clip, but it is exactly two, and they are disjoint so emitting both
     * draws nothing twice. That was previously two full renders, and a render costs far more than the
     * clipping in it.</p>
     */
    private final Plane[][] groups;
    private final MorphSway sway;

    /**
     * A second consumer given every vertex this one is handed, <b>unclipped</b>.
     *
     * <h2>Why the band lives here rather than in a pass of its own</h2>
     * <p>The band used to be a third full walk of the body: a whole render of the model, every feature
     * renderer the wearer has, one more set of layer switches — to draw a line two pixels tall. Measured
     * at about two milliseconds a frame, against roughly two and a quarter for drawing the entire
     * player. The geometry it needs is the same geometry passing through here, so it takes it from here
     * and the walk is not repeated.</p>
     *
     * <p>Unclipped on purpose. The band lights the silhouette of the whole form, not the part of it this
     * pass happens to be keeping — clipping it would put the glow only on the side of the rim this pass
     * owns, which is half a rim.</p>
     *
     * <p>Not a wrapper around this consumer, which is the whole point: ETF's compatibility mixin
     * implements {@code ETFVertexConsumer} <em>on this class</em>, and anything wrapping it loses that
     * identity and silently turns the emissive layer off. That is exactly how the eyes broke the first
     * time, so the capability goes into the object that already has the identity.</p>
     */
    private VertexConsumer band;

    private final Vertex[] quad = new Vertex[4];
    private int filled;

    private Vertex[] polygon = new Vertex[MAX_VERTICES];
    private Vertex[] scratch = new Vertex[MAX_VERTICES];

    /** The vertex being assembled by the chained builder path. */
    private final Vertex pending = new Vertex();

    // Sway only: one cell of a subdivided face, and the two edge points it is interpolated between.
    private final Vertex[] cell = new Vertex[4];
    private final Vertex edgeA = new Vertex();
    private final Vertex edgeB = new Vertex();

    /**
     * The provider this clipper was handed out by.
     *
     * <p>Only read by the ETF compatibility mixin, which reports it as ETF's provider so that the
     * emissive overlay ETF draws is fetched back through here and clipped exactly like the body it
     * belongs to. Reporting the underlying immediate provider instead would work, but would leave the
     * glow unclipped and floating outside the form it came from.</p>
     */
    VertexConsumerProvider owner;

    public FormClipVertexConsumer(VertexConsumer delegate, Matrix4f toEntitySpace,
                                 MorphSway sway, Plane[][] groups) {
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.m00 = toEntitySpace.m00(); this.m01 = toEntitySpace.m01(); this.m02 = toEntitySpace.m02();
        this.m10 = toEntitySpace.m10(); this.m11 = toEntitySpace.m11(); this.m12 = toEntitySpace.m12();
        this.m20 = toEntitySpace.m20(); this.m21 = toEntitySpace.m21(); this.m22 = toEntitySpace.m22();
        this.m30 = toEntitySpace.m30(); this.m31 = toEntitySpace.m31(); this.m32 = toEntitySpace.m32();
        this.sway = sway;
        this.groups = groups;

        for (int i = 0; i < 4; i++) quad[i] = new Vertex();
        for (int i = 0; i < 4; i++) cell[i] = new Vertex();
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

    /** Sets the band this pass draws alongside its own geometry. Null for a pass that draws none. */
    void band(VertexConsumer band) {
        this.band = band;
    }

    @Override
    public void vertex(float x, float y, float z,
                       float r, float g, float b, float a,
                       float u, float v,
                       int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        verticesIn++;
        MorphTransitionRenderer.Profiler.vertices++;

        if (band != null) {
            band.vertex(x, y, z, r, g, b, a, u, v, overlay, light, normalX, normalY, normalZ);
        }

        Vertex target = quad[filled];
        target.x = x; target.y = y; target.z = z;
        locate(target);
        target.r = r; target.g = g; target.b = b; target.a = a;
        target.u = u; target.v = v;
        target.overlay = overlay; target.light = light;
        target.nx = normalX; target.ny = normalY; target.nz = normalZ;

        if (++filled == 4) {
            clipAndEmit();
            filled = 0;
        }
    }

    /**
     * Where this vertex is in the body's own space. Its own position is its angle's origin, until a
     * cell says otherwise.
     */
    private void locate(Vertex vertex) {
        // The matrix multiplied out by hand rather than through a Vector4f, because this runs for
        // every vertex of every face on both walks and a heap allocation per vertex is garbage-collector
        // work for nothing. The translation column is the fourth; w is one.
        float x = vertex.x, y = vertex.y, z = vertex.z;
        vertex.ex = m00 * x + m10 * y + m20 * z + m30;
        vertex.ey = m01 * x + m11 * y + m21 * z + m31;
        vertex.ez = m02 * x + m12 * y + m22 * z + m32;
        vertex.ox = vertex.ex;
        vertex.oy = vertex.ey;
        vertex.oz = vertex.ez;
    }

    /**
     * One angle for a whole face, taken at its centre — the mean of a parallelogram's corners. The
     * centre is also which pixel this is, for a look that flips its pixels one by one.
     */
    private static void centreOrigin(Vertex[] face) {
        float cx = (face[0].ex + face[1].ex + face[2].ex + face[3].ex) * 0.25F;
        float cy = (face[0].ey + face[1].ey + face[2].ey + face[3].ey) * 0.25F;
        float cz = (face[0].ez + face[1].ez + face[2].ez + face[3].ez) * 0.25F;
        for (Vertex v : face) {
            v.ox = cx;
            v.oy = cy;
            v.oz = cz;
        }
    }

    /**
     * Cuts the buffered face up — under sway — and clips each piece.
     *
     * <p>The clipper finds where each <em>edge</em> crosses the plane and joins the crossings with a
     * straight segment, which is exactly right for a flat cut and exactly wrong for a curved one: on
     * a face the size of a torso the curve was collapsing to one diagonal. So the face is first split
     * into as many cells as the curve needs across it, and every new corner is located afresh from
     * its own position rather than inheriting an interpolated height — interpolating the height would
     * put the straight line right back.</p>
     *
     * <p>Pixelated, every corner of a cell then takes the cell's <em>centre</em> as its angle, so the
     * whole cell gets one offset and the cut across it is a single flat step. Smooth, each corner
     * keeps its own and the cut ramps across the cell.</p>
     *
     * <p>With sway off this is the single call it always was.</p>
     */
    private void clipAndEmit() {
        if (!sway.isOn()) {
            clipAndEmit(quad);
            return;
        }

        // Most of a body is nowhere near a rim, and subdividing it is the single most expensive thing
        // this effect does. A face is only cut up if a rim can actually cross it — worked out from the
        // face's own height range against where the rim sits beside that face, so the answer holds for
        // every point on the face and not merely its corners.
        float minY = Math.min(Math.min(quad[0].ey, quad[1].ey), Math.min(quad[2].ey, quad[3].ey));
        float maxY = Math.max(Math.max(quad[0].ey, quad[1].ey), Math.max(quad[2].ey, quad[3].ey));

        // The stretch of body this face occupies, as an angle. Asking the rim about only this stretch
        // is the difference between "could the rim be here" and "is the rim here", and nearly every
        // face on a player answers no to the second while answering yes to the first.
        float a0 = MorphSway.angleOf(quad[0].ex, quad[0].ez);
        float a1 = MorphSway.angleOf(quad[1].ex, quad[1].ez);
        float a2 = MorphSway.angleOf(quad[2].ex, quad[2].ez);
        float a3 = MorphSway.angleOf(quad[3].ex, quad[3].ez);
        angleLow = Math.min(Math.min(a0, a1), Math.min(a2, a3));
        angleHigh = Math.max(Math.max(a0, a1), Math.max(a2, a3));

        boolean crossed = false;
        for (Plane[] group : groups) {
            if (classify(group, minY, maxY) == CROSSING) {
                crossed = true;
                break;
            }
        }

        if (!crossed) {
            // Every region either holds this face entirely or misses it entirely, so no cut can fall
            // inside it and there is nothing to subdivide or clip. At most one region can hold it,
            // since the regions of a pass never overlap.
            for (Plane[] group : groups) {
                if (classify(group, minY, maxY) == INSIDE) {
                    for (Vertex vertex : quad) emit(vertex);
                    return;
                }
            }
            return;
        }

        int across = sway.cellsAlong(quad[0].ex, quad[0].ey, quad[0].ez, quad[1].ex, quad[1].ey, quad[1].ez);
        int down = sway.cellsAlong(quad[0].ex, quad[0].ey, quad[0].ez, quad[3].ex, quad[3].ey, quad[3].ez);

        if (across == 1 && down == 1) {
            // A face smaller than a cell is one cell, and a cell has one angle.
            if (sway.pixel()) centreOrigin(quad);
            clipAndEmit(quad);
            return;
        }

        for (int j = 0; j < down; j++) {
            float t0 = (float) j / down;
            float t1 = (float) (j + 1) / down;

            for (int i = 0; i < across; i++) {
                float s0 = (float) i / across;
                float s1 = (float) (i + 1) / across;

                corner(cell[0], s0, t0);
                corner(cell[1], s1, t0);
                corner(cell[2], s1, t1);
                corner(cell[3], s0, t1);

                if (sway.pixel()) centreOrigin(cell);

                clipAndEmit(cell);
            }
        }
    }

    /** One corner of a cell, bilinear across the buffered face, then located from where it landed. */
    private void corner(Vertex out, float s, float t) {
        edgeA.lerp(quad[0], quad[1], s);
        edgeB.lerp(quad[3], quad[2], s);
        out.lerp(edgeA, edgeB, t);
        locate(out);
    }

    private static final int OUTSIDE = 0;
    private static final int INSIDE = 1;
    private static final int CROSSING = 2;

    /** Whether this group holds all of a face whose heights span {@code minY..maxY}, none, or some. */
    private int classify(Plane[] group, float minY, float maxY) {
        boolean whole = true;

        for (Plane plane : group) {
            // The cut this plane makes beside this face sits between limit+low and limit+high.
            sway.offsetRange(angleLow, angleHigh, plane.rim(), range);
            float low = plane.limit() + range[0];
            float high = plane.limit() + range[1];

            if (plane.keepAbove()) {
                if (maxY < low) return OUTSIDE;
                if (minY < high) whole = false;
            } else {
                if (minY > high) return OUTSIDE;
                if (maxY > low) whole = false;
            }
        }

        return whole ? INSIDE : CROSSING;
    }

    /** The angle stretch of the face being handled, and scratch for the rim's answer about it. */
    private float angleLow;
    private float angleHigh;
    private final float[] range = new float[2];

    private void clipAndEmit(Vertex[] source) {
        MorphTransitionRenderer.Profiler.cells++;
        for (Plane[] group : groups) {
            clipAndEmit(source, group);
        }
    }

    private void clipAndEmit(Vertex[] source, Plane[] group) {
        // In pixel mode every corner of a cell shares one angle, so each plane's offset is one number
        // for the whole cell and the cell can be placed exactly: wholly inside goes out untouched,
        // wholly outside goes nowhere, and only a cell the shifted plane actually passes through pays
        // for the polygon copy and the clip. Most cells of a departing walk are on the far side of the
        // other rim's group entirely, and this is what stops them being clipped against it anyway.
        if (sway.pixel()) {
            float minY = Math.min(Math.min(source[0].ey, source[1].ey), Math.min(source[2].ey, source[3].ey));
            float maxY = Math.max(Math.max(source[0].ey, source[1].ey), Math.max(source[2].ey, source[3].ey));
            float angle = MorphSway.angleOf(source[0].ox, source[0].oz);
            boolean whole = true;

            for (Plane plane : group) {
                float limit = plane.limit() + sway.offsetAt(angle, plane.rim())
                        + sway.scatterAt(source[0].ox, source[0].oy, source[0].oz, plane.rim());
                if (plane.keepAbove()) {
                    if (maxY < limit) return;
                    if (minY < limit) whole = false;
                } else {
                    if (minY > limit) return;
                    if (maxY > limit) whole = false;
                }
            }

            if (whole) {
                for (Vertex vertex : source) emit(vertex);
                return;
            }
        }

        int count = 4;
        for (int i = 0; i < 4; i++) polygon[i].set(source[i]);

        for (Plane plane : group) {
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
        // This plane's view of every vertex's height, worked out here because the offset is the
        // plane's own — a different rim shape on the next plane will see different heights.
        if (sway.pixel()) {
            // One angle per cell, so one offset per plane, looked up once rather than per corner.
            float offset = sway.offsetAt(MorphSway.angleOf(polygon[0].ox, polygon[0].oz), plane.rim())
                    + sway.scatterAt(polygon[0].ox, polygon[0].oy, polygon[0].oz, plane.rim());
            for (int i = 0; i < count; i++) {
                polygon[i].height = polygon[i].ey - offset;
            }
        } else {
            for (int i = 0; i < count; i++) {
                Vertex v = polygon[i];
                v.height = v.ey - sway.offsetAt(MorphSway.angleOf(v.ox, v.oz), plane.rim());
            }
        }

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
        locate(pending);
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
