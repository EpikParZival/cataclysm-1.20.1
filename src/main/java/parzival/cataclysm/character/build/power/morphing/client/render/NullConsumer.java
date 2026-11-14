package parzival.cataclysm.character.build.power.morphing.client.render;

import net.minecraft.client.render.VertexConsumer;

/**
 * Swallows geometry a pass must not draw, without disturbing the pass around it.
 *
 * <p>Used where a renderer will emit something regardless and the alternative would be to stop it
 * emitting at all: gear that a nominated pass has already drawn whole, and item layers the
 * transformation band must not paint over. Returning a real buffer would draw it twice; returning
 * null would break the renderer.</p>
 */
public final class NullConsumer implements VertexConsumer {

    public static final NullConsumer INSTANCE = new NullConsumer();

    private NullConsumer() {
    }

    @Override
    public void vertex(float x, float y, float z, float r, float g, float b, float a,
                       float u, float v, int overlay, int light,
                       float normalX, float normalY, float normalZ) {
    }

    @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
    @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
    @Override public VertexConsumer texture(float u, float v) { return this; }
    @Override public VertexConsumer overlay(int u, int v) { return this; }
    @Override public VertexConsumer light(int u, int v) { return this; }
    @Override public VertexConsumer normal(float x, float y, float z) { return this; }
    @Override public void next() { }
    @Override public void fixedColor(int r, int g, int b, int a) { }
    @Override public void unfixColor() { }
}
