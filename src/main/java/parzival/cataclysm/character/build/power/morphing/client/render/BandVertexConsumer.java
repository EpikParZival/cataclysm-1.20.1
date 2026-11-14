package parzival.cataclysm.character.build.power.morphing.client.render;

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
 *
 * <h2>Faces are held, so the ones that cannot light can be dropped</h2>
 * <p>The band's texture is sixty-four rows tall and <b>two of them are not transparent</b>. Every
 * other face this consumer was ever handed — the overwhelming majority of a body, on every pass, on
 * every frame — was transformed, given a UV, and pushed through the pipeline to draw exactly nothing.
 * Additive blending with a transparent source contributes zero, so dropping those faces is not an
 * approximation, it is the same picture with the wasted work removed. Faces are therefore buffered a
 * quad at a time and tested against the rim before anything is emitted.</p>
 *
 * <h2>Sway: the same cut the clipper made, lit</h2>
 * <p>Under sway the height a vertex reports is bent by this rim's own shape before it is compared to
 * the rim — the identical question the clipper asked of the identical numbers, which is the only
 * thing keeping the light on the join. And because a sine sampled at a face's two corners is a
 * straight line, a face near the rim is cut into pieces first, exactly as the clipper does.</p>
 */
public final class BandVertexConsumer implements VertexConsumer {

    /** One row of the 64-row texture, as a fraction of V. */
    private static final float ROW_V = 1.0F / 64.0F;

    /** How many of those rows are lit — measured from the texture, see {@link #LIT_HALF_V}. */
    private static final float LIT_ROWS = 2.0F;

    /**
     * The height range the texture's V axis has to span for the lit rows to come out this tall.
     *
     * <p>The line's thickness is a config value in blocks; the texture's lit part is a fixed two rows
     * of sixty-four. Stretching the whole texture over a window of {@code thickness / (2/64)} blocks
     * puts those two rows over exactly that thickness. The rest of the window is transparent rows,
     * which is the same nothing a clamped vertex contributes.</p>
     */
    public static float windowFor(float thicknessBlocks) {
        return thicknessBlocks / (LIT_ROWS * ROW_V);
    }

    /**
     * How far either side of {@code v = 0.5} the texture has anything to draw, as a fraction of V.
     *
     * <p><b>Measured from the texture, not assumed.</b> {@code morph_transition_rim.png} is 16×64 and
     * rows 31 and 32 are the only two that are not fully transparent, so the drawable band is one
     * row either side of centre: {@code 1/64}. Doubled here as margin, because being wrong about this
     * would silently clip the top or bottom row off the rim, and a rim missing a row looks like a
     * tuning problem rather than a bug.</p>
     */
    private static final float LIT_HALF_V = 2.0F / 64.0F;

    /**
     * The height range this pass's V axis spans, in blocks — {@link #windowFor} scaled by how big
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
    private final float m00, m01, m02, m10, m11, m12, m20, m21, m22, m30, m31, m32;

    /**
     * The rims this consumer lights, in blocks above the body's feet, already quantised by the caller.
     *
     * <p><b>Both rims in one consumer, rather than one consumer each behind a splitter.</b> Two
     * consumers meant every vertex of the body was transformed into body space twice and tested
     * twice, and the profiler said so plainly: more vertices reached the band than reached the
     * clipper that feeds it. They share the transform because it is the same transform.</p>
     */
    private final float[] rims;

    private final MorphSway sway;

    /** Each rim's own shape — its phase and how far its fast parts have run ahead. */
    private final MorphSway.Rim[] shapes;

    /** The rim being emitted right now, so the per-corner helpers know whose offset to ask for. */
    private MorphSway.Rim shape;
    private float rim;

    /**
     * How far a face's own height can be from the rim and still light something.
     *
     * <p>The drawable rows, widened by the furthest this rim's shape can move a vertex. Anything
     * outside it cannot contribute, whatever its corners do in between.</p>
     */
    private final float litHalf;

    /** {@link #litHalf} widened by the furthest any of these rims can wander. See the constructor. */
    private final float reach;

    private final float[] range = new float[2];

    /**
     * How bright this band is drawn — the fade envelope, white at full.
     *
     * <p>Kept apart from the tint below because the two do different things: this scales every channel
     * together, and the tint takes channels away from the middle of the line only.</p>
     */
    private final float intensity;

    /** The configured colour, 0 to 1 a channel, and how far towards it the middle of the line is taken; what the edges go to. */
    private final float[] tint;
    private final float tintStrength;
    private final float[] edge;

    /** UV for the vertex currently being written. */
    private float currentU;
    private float currentV;

    // A face is held until its fourth vertex, so it can be tested against the rim and dropped whole.
    private final float[] hx = new float[4], hy = new float[4], hz = new float[4];
    private final float[] hnx = new float[4], hny = new float[4], hnz = new float[4];
    /** Each held corner in the body's own space, which the rim test and the cell maths both need. */
    private final float[] ex = new float[4], ey = new float[4], ez = new float[4];
    private int held;

    /**
     * Where the lit cells are reported, so the seam light can stand on the rim as drawn rather than on
     * a guess at the body's shape. Null for passes nothing else stands on — the first-person arm.
     */
    @org.jetbrains.annotations.Nullable
    private final MorphRimProfile.Frame profile;

    /** The profile's slot for the rim being emitted right now, or -1. */
    private int profileSlot = -1;

    public BandVertexConsumer(VertexConsumer delegate, Matrix4f toEntitySpace, float[] rims,
                              float window, MorphSway sway, MorphSway.Rim[] shapes,
                              float intensity, float[] tint, float tintStrength, float[] edge,
                              @org.jetbrains.annotations.Nullable MorphRimProfile.Frame profile) {
        this.profile = profile;
        this.delegate = delegate;
        this.toEntitySpace = toEntitySpace;
        this.m00 = toEntitySpace.m00(); this.m01 = toEntitySpace.m01(); this.m02 = toEntitySpace.m02();
        this.m10 = toEntitySpace.m10(); this.m11 = toEntitySpace.m11(); this.m12 = toEntitySpace.m12();
        this.m20 = toEntitySpace.m20(); this.m21 = toEntitySpace.m21(); this.m22 = toEntitySpace.m22();
        this.m30 = toEntitySpace.m30(); this.m31 = toEntitySpace.m31(); this.m32 = toEntitySpace.m32();
        this.rims = rims;
        this.sway = sway;
        this.shapes = shapes;
        this.window = window;
        this.intensity = intensity;
        this.tint = tint;
        this.tintStrength = tintStrength;
        this.edge = edge;

        // How far from a rim a lit row can still be found, once the band has been stretched by the
        // thickest a rim ever gets. Where the rim actually runs is asked per face, of the stretch of
        // body that face occupies; this is only how tall the lit part is.
        this.litHalf = window * (1.0F + sway.thicknessVariation()) * LIT_HALF_V;

        // The widest any of these rims can wander, for the test that runs before a face has been
        // fully transformed. Conservative on purpose: it decides only whether the rest of the
        // transform is worth doing.
        float widest = 0.0F;
        for (MorphSway.Rim each : shapes) widest = Math.max(widest, sway.maxOffset(each));
        this.reach = litHalf + widest;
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
        hnx[held] = normalX; hny[held] = normalY; hnz[held] = normalZ;
        hold(x, y, z);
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
        hx[held] = (float) x;
        hy[held] = (float) y;
        hz[held] = (float) z;
        locateHeight(held);
        return this;
    }

    // -------------------------------------------------------------------------
    // Holding a face, and dropping the ones that cannot light
    // -------------------------------------------------------------------------

    private void hold(float x, float y, float z) {
        MorphTransitionRenderer.Profiler.bandVertices++;
        hx[held] = x; hy[held] = y; hz[held] = z;
        locateHeight(held);

        if (++held == 4) {
            held = 0;
            emitHeld();
        }
    }

    /**
     * The corner's height in body space, and only its height.
     *
     * <p>One row of the matrix instead of three, because height alone decides whether a face can
     * light anything, and almost none of them can. Twenty thousand vertices a frame reached this
     * consumer to produce a few hundred faces of band; two thirds of the arithmetic that cost was
     * being thrown away.</p>
     */
    private void locateHeight(int corner) {
        ey[corner] = m01 * hx[corner] + m11 * hy[corner] + m21 * hz[corner] + m31;
    }

    /**
     * Tells the profile about a piece of rim this face really lights, placed on the surface.
     *
     * <h2>Only what is lit, and only where the surface is</h2>
     * <p>The cells this consumer emits are the ones that <em>might</em> reach a lit row — the test has
     * margin in it, on purpose, because dropping a cell that should have drawn is worse than drawing a
     * transparent one. Reporting all of them put the seam light on rim that was not visibly there: a
     * flat face such as the top of a head passed the test while the rim was still a sixth of a block
     * above it, and the rays were stood at the rim's height — floating over the head with a gap under
     * them, and lingering after the lit line had gone.</p>
     *
     * <p>So a piece is reported only if the lit line itself — one row of the texture either side of the
     * rim — overlaps the height this piece covers, and its height is clamped into that range. Up the side
     * of a body that is the rim's own height, as before. On a flat face it is the face.</p>
     *
     * @param low  the lowest this piece of surface reaches
     * @param high the highest
     */
    private void report(float x, float z, float low, float high) {
        float line = rim + cellOffset;

        // A touch over one row either side. It was a row and a half, to stop pieces blinking as the rim
        // crossed rows; that job now belongs to the profile, which tells a dropout from the rim leaving.
        // The extra half row was light reported where the line had already gone — on a flat face such as
        // the top of a head, rays standing after the rim had visibly passed.
        float lit = cellSpan * ROW_V * 1.1F;
        if (high < line - lit || low > line + lit) return;

        profile.record(profileSlot, x, MathHelper.clamp(line, low, high), z, fnx, fny, fnz);
    }

    /** The held face's normal in body space, for the profile. See {@link #faceNormal}. */
    private float fnx, fny, fnz;

    /**
     * Which way the held face points, in body space, for the seam light to shine along.
     *
     * <p>The model's own normal, carried in with the vertex, rather than one worked out from the corners:
     * that one's sign depends on winding, which is a convention a modded model is free to break, whereas
     * the supplied normal is what the game lights the face by and so is outward by definition. It
     * arrives in the camera's rotation like the positions do, so it goes through the same matrix's
     * rotation — and is normalised afterwards, because a scaled model's normal matrix scales too.</p>
     *
     * <p>A face with no usable normal gets the flat direction away from the body's axis, which is the
     * right answer for every upright side of every cuboid.</p>
     */
    private void faceNormal() {
        float x = hnx[0], y = hny[0], z = hnz[0];
        float bx = m00 * x + m10 * y + m20 * z;
        float by = m01 * x + m11 * y + m21 * z;
        float bz = m02 * x + m12 * y + m22 * z;
        float length = MathHelper.sqrt(bx * bx + by * by + bz * bz);

        if (length > 1.0e-4F) {
            fnx = bx / length;
            fny = by / length;
            fnz = bz / length;
            return;
        }

        float cx = (ex[0] + ex[1] + ex[2] + ex[3]) * 0.25F;
        float cz = (ez[0] + ez[1] + ez[2] + ez[3]) * 0.25F;
        float flat = MathHelper.sqrt(cx * cx + cz * cz);
        fnx = flat > 1.0e-4F ? cx / flat : 1.0F;
        fny = 0.0F;
        fnz = flat > 1.0e-4F ? cz / flat : 0.0F;
    }

    /** The rest of the corner's position, worked out only for a face that survived the height test. */
    private void locateAround() {
        for (int corner = 0; corner < 4; corner++) {
            float x = hx[corner], y = hy[corner], z = hz[corner];
            ex[corner] = m00 * x + m10 * y + m20 * z + m30;
            ez[corner] = m02 * x + m12 * y + m22 * z + m32;
        }
    }

    private void emitHeld() {
        // Two rows out of sixty-four are drawable, so a face that cannot reach a lit row anywhere is
        // transparent everywhere and is simply not drawn. This is the whole of the transformation's
        // cost on most of a body, on every pass, on every frame — so it is done on the height alone,
        // before the rest of each corner's position has been worked out.
        float minY = Math.min(Math.min(ey[0], ey[1]), Math.min(ey[2], ey[3]));
        float maxY = Math.max(Math.max(ey[0], ey[1]), Math.max(ey[2], ey[3]));

        boolean any = false;
        for (float candidate : rims) {
            if (minY - candidate <= reach && maxY - candidate >= -reach) {
                any = true;
                break;
            }
        }
        if (!any) return;

        locateAround();
        if (profile != null) faceNormal();

        for (int index = 0; index < rims.length; index++) {
            rim = rims[index];
            shape = shapes[index];

            if (minY - rim > reach || maxY - rim < -reach) continue;

            profileSlot = profile != null ? profile.slotOf(rim) : -1;

            emitRim(minY, maxY);
        }
    }

    /** One rim's contribution to the face currently held. */
    private void emitRim(float minY, float maxY) {
        if (!sway.isOn()) {
            // A level cut: the rim is exactly where it says it is, so the test needs no slack.
            if (minY - rim > litHalf || maxY - rim < -litHalf) return;

            for (int i = 0; i < 4; i++) {
                prepare(ex[i], ez[i]);
                place(ex[i], ey[i]);
                emit(hx[i], hy[i], hz[i], hnx[i], hny[i], hnz[i]);
                if (profileSlot >= 0) report(ex[i], ez[i], minY, maxY);
            }
            MorphTransitionRenderer.Profiler.bandFaces++;
            return;
        }

        // Where this rim actually is beside this face, rather than how far it strays anywhere — the
        // same question the clipper asks, and for the same reason: at any real amplitude the
        // whole-body bound calls nearly every face on a player a candidate.
        float a0 = MorphSway.angleOf(ex[0], ez[0]);
        float a1 = MorphSway.angleOf(ex[1], ez[1]);
        float a2 = MorphSway.angleOf(ex[2], ez[2]);
        float a3 = MorphSway.angleOf(ex[3], ez[3]);
        sway.offsetRange(Math.min(Math.min(a0, a1), Math.min(a2, a3)),
                Math.max(Math.max(a0, a1), Math.max(a2, a3)), shape, range);

        if (minY - range[1] - rim > litHalf || maxY - range[0] - rim < -litHalf) return;

        int across = sway.cellsAlong(ex[0], ey[0], ez[0], ex[1], ey[1], ez[1]);
        int down = sway.cellsAlong(ex[0], ey[0], ez[0], ex[3], ey[3], ez[3]);

        for (int j = 0; j < down; j++) {
            float t0 = (float) j / down;
            float t1 = (float) (j + 1) / down;

            for (int i = 0; i < across; i++) {
                float s0 = (float) i / across;
                float s1 = (float) (i + 1) / across;

                // The same face-level test, per cell: a cell none of whose corners can reach a lit
                // row would go out as four vertices of transparent texture. On a face cut into a grid
                // that is most of its cells, and on a pass drawing the whole body it is most of the
                // band's vertices.
                float y0 = bilinear(ey, s0, t0), y1 = bilinear(ey, s1, t0);
                float y2 = bilinear(ey, s1, t1), y3 = bilinear(ey, s0, t1);
                float cellLow = Math.min(Math.min(y0, y1), Math.min(y2, y3));
                float cellHigh = Math.max(Math.max(y0, y1), Math.max(y2, y3));

                // The same question the clipper asked, because the light sits on the cut only while
                // both passes place the edge identically.
                if (sway.pixel()) {
                    // One angle for the whole cell, taken at its centre, so the band across it is one
                    // flat step — the same step the clipper cut, in the same place. Exact, so the
                    // test needs no slack.
                    float ms = (s0 + s1) * 0.5F;
                    float mt = (t0 + t1) * 0.5F;
                    prepare(bilinear(ex, ms, mt), bilinear(ez, ms, mt));
                    // A scattering look's pixel flips at its own height; the light sits on it as it does.
                    cellOffset += sway.scatterAt(bilinear(ex, ms, mt), bilinear(ey, ms, mt),
                            bilinear(ez, ms, mt), shape);

                    float lit = cellSpan * LIT_HALF_V;
                    if (cellLow - cellOffset - rim > lit || cellHigh - cellOffset - rim < -lit) continue;

                    emitCorner(s0, t0);
                    emitCorner(s1, t0);
                    emitCorner(s1, t1);
                    emitCorner(s0, t1);
                    if (profileSlot >= 0) report(bilinear(ex, ms, mt), bilinear(ez, ms, mt), cellLow, cellHigh);
                } else {
                    // Each corner's angle, worked out once and used twice: to place the cell against
                    // where the rim runs beside it, and then to place the corners themselves. Asking
                    // atan2 again for the second would double the cost of the mode this is meant to
                    // make affordable.
                    float c0 = MorphSway.angleOf(bilinear(ex, s0, t0), bilinear(ez, s0, t0));
                    float c1 = MorphSway.angleOf(bilinear(ex, s1, t0), bilinear(ez, s1, t0));
                    float c2 = MorphSway.angleOf(bilinear(ex, s1, t1), bilinear(ez, s1, t1));
                    float c3 = MorphSway.angleOf(bilinear(ex, s0, t1), bilinear(ez, s0, t1));

                    sway.offsetRange(Math.min(Math.min(c0, c1), Math.min(c2, c3)),
                            Math.max(Math.max(c0, c1), Math.max(c2, c3)), shape, range);

                    if (cellLow - range[1] - rim > litHalf || cellHigh - range[0] - rim < -litHalf) continue;

                    prepareAngle(c0);
                    emitCorner(s0, t0);
                    prepareAngle(c1);
                    emitCorner(s1, t0);
                    prepareAngle(c2);
                    emitCorner(s1, t1);
                    prepareAngle(c3);
                    emitCorner(s0, t1);
                    if (profileSlot >= 0) {
                        float ms = (s0 + s1) * 0.5F;
                        float mt = (t0 + t1) * 0.5F;
                        report(bilinear(ex, ms, mt), bilinear(ez, ms, mt), cellLow, cellHigh);
                    }
                }
                MorphTransitionRenderer.Profiler.bandFaces++;
            }
        }
    }

    /** One corner of a cell, with the angle its offset is taken at. */
    private void emitCorner(float s, float t) {
        place(bilinear(ex, s, t), bilinear(ey, s, t));

        emit(bilinear(hx, s, t), bilinear(hy, s, t), bilinear(hz, s, t),
                bilinear(hnx, s, t), bilinear(hny, s, t), bilinear(hnz, s, t));
    }

    private void emit(float x, float y, float z, float nx, float ny, float nz) {
        // The colour sits in the middle of the line and lets go of it towards the top and bottom edges,
        // so a tinted band reads as a white-edged line with colour through its core rather than a line
        // painted flat in one colour. V is height across the band with 0.5 on the rim itself, so the
        // distance from the middle is the whole shape: full tint at 0.5, none at either edge.
        //
        // Squared, because a straight ramp still leaves most of the line's height visibly coloured —
        // which is the "very green" this exists to answer.
        float fromMiddle = Math.min(1.0F, Math.abs(currentV - 0.5F) * 2.0F);
        float towardsColour = (1.0F - fromMiddle) * (1.0F - fromMiddle) * tintStrength;

        delegate.vertex(x, y, z,
                channel(0, towardsColour),
                channel(1, towardsColour),
                channel(2, towardsColour), 1.0F,
                currentU, currentV,
                OverlayTexture.DEFAULT_UV, 0xF000F0,
                nx, ny, nz);
    }

    /** One channel between the edge's colour (white, for most) and the tint, brought down by the fade envelope. */
    private float channel(int i, float towardsColour) {
        return (edge[i] + (tint[i] - edge[i]) * towardsColour) * intensity;
    }

    private static float bilinear(float[] corners, float s, float t) {
        float top = corners[0] + (corners[1] - corners[0]) * s;
        float bottom = corners[3] + (corners[2] - corners[3]) * s;
        return top + (bottom - top) * t;
    }

    /**
     * Fixes the rim's offset and thickness at one angle, for every corner placed after it.
     *
     * <p>Split from placing the corner because in pixel mode a cell's four corners share the angle,
     * and the lookup — an {@code atan2} and two table reads — is then done once rather than four
     * times. Smooth mode prepares per corner, as it always did.</p>
     *
     * <p>V is height relative to this pass's rim, so {@code v = 0.5} is the rim itself. U spreads
     * the noise horizontally across the body — deliberately not a repeating coordinate, because a
     * value that wraps produces a seam where interpolation runs backwards through the whole texture
     * between two adjacent vertices.</p>
     *
     * <p>The height is bent by this rim's shape at the given angle — the same warp the clipper
     * applied, for the same reason: the light has to sit on the cut, and the only thing guaranteeing
     * that is both passes asking the identical question. The window is stretched or squeezed by the
     * shape's thickness at the same angle, which is how the band gets fatter here and thinner
     * there.</p>
     */
    private void prepare(float originX, float originZ) {
        prepareAngle(MorphSway.angleOf(originX, originZ));
    }

    /** The same, for a caller that already knows the angle and should not pay for it twice. */
    private void prepareAngle(float angle) {
        cellOffset = sway.offsetAt(angle, shape);
        cellSpan = window * sway.thicknessAt(angle, shape);
    }

    /** The texture coordinate of a point, against the offset and span {@link #prepare} set. */
    private void place(float localX, float localY) {
        currentV = MathHelper.clamp((localY - cellOffset - rim) / cellSpan + 0.5F, 0.0F, 1.0F);
        currentU = MathHelper.clamp((localX + 1.0F) * 0.5F, 0.0F, 1.0F);
    }

    /** This rim's offset at the angle last prepared, in blocks, and the height its V axis spans. */
    private float cellOffset;
    private float cellSpan;

    // -------------------------------------------------------------------------
    // The chained builder path: everything but position is this consumer's own
    // -------------------------------------------------------------------------

    /** The model's own colour is discarded: the band is its own light, not a tint of the skin. */
    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        // The hurt flash and the creeper flash have no business tinting this.
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        hnx[held] = x; hny[held] = y; hnz[held] = z;
        return this;
    }

    @Override
    public void next() {
        if (++held == 4) {
            held = 0;
            emitHeld();
        }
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
