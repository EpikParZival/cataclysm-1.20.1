package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Holds the band's vertices until the body has finished drawing, then writes them all at once.
 *
 * <h2>The two reasons this has to exist</h2>
 * <p>The band is emitted by the same walk of the body that draws the body, which saves a whole render.
 * But it draws on a <b>different render layer</b>, and that runs straight into how
 * {@code VertexConsumerProvider.Immediate} works.</p>
 *
 * <p><b>Correctness.</b> Immediate is not a lookup table: it tracks one current layer and flushes the
 * previous one when that changes. A buffer fetched once and written to later is a buffer vanilla has
 * already drawn and moved past — which produced a smear of stretched geometry across the body, exactly
 * the failure {@code FormClipProvider} carries a comment about. Writing after the walk means fetching
 * the buffer at the moment it is used, which is the only time it is valid.</p>
 *
 * <p><b>Speed.</b> Even fetched correctly, alternating between the body's layer and the band's once per
 * face would make Immediate flush on every switch — one draw call per face, which is worse than the
 * extra render this was meant to remove. Recorded and replayed, there is exactly one switch.</p>
 *
 * <p>Only the fourteen-argument overload is recorded, because that is the only one the band ever emits
 * through. Anything else arriving here is a bug rather than a case to handle, and would be silently
 * dropped — which is why the chained builder methods are not implemented as no-ops that pretend.</p>
 */
public final class DeferredVertexBuffer implements VertexConsumer {

    /** Position, colour, uv, normal. Overlay and light are per-vertex too, kept alongside as ints. */
    private static final int FLOATS = 12;

    private float[] floats = new float[FLOATS * 512];
    private int[] ints = new int[2 * 512];
    private int count;

    /** Forgets everything recorded, for reuse across frames without reallocating. */
    public void reset() {
        count = 0;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    @Override
    public void vertex(float x, float y, float z,
                       float r, float g, float b, float a,
                       float u, float v,
                       int overlay, int light,
                       float normalX, float normalY, float normalZ) {
        if ((count + 1) * FLOATS > floats.length) {
            floats = java.util.Arrays.copyOf(floats, floats.length * 2);
            ints = java.util.Arrays.copyOf(ints, ints.length * 2);
        }

        int f = count * FLOATS;
        floats[f] = x; floats[f + 1] = y; floats[f + 2] = z;
        floats[f + 3] = r; floats[f + 4] = g; floats[f + 5] = b; floats[f + 6] = a;
        floats[f + 7] = u; floats[f + 8] = v;
        floats[f + 9] = normalX; floats[f + 10] = normalY; floats[f + 11] = normalZ;

        int i = count * 2;
        ints[i] = overlay;
        ints[i + 1] = light;

        count++;
    }

    /** Writes everything recorded into a buffer fetched now, and forgets it. */
    public void flush(VertexConsumer out) {
        for (int vertex = 0; vertex < count; vertex++) {
            int f = vertex * FLOATS;
            int i = vertex * 2;

            out.vertex(floats[f], floats[f + 1], floats[f + 2],
                    floats[f + 3], floats[f + 4], floats[f + 5], floats[f + 6],
                    floats[f + 7], floats[f + 8],
                    ints[i], ints[i + 1],
                    floats[f + 9], floats[f + 10], floats[f + 11]);
        }

        count = 0;
    }

    // -------------------------------------------------------------------------
    // Never used by the band, and deliberately not faked
    // -------------------------------------------------------------------------

    @Override
    public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer light(int u, int v) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public void next() {
        throw new UnsupportedOperationException("the band emits through the packed overload only");
    }

    @Override
    public void fixedColor(int r, int g, int b, int a) {
    }

    @Override
    public void unfixColor() {
    }
}
