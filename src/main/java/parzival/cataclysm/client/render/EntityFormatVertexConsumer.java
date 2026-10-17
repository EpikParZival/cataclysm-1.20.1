package parzival.cataclysm.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;

/**
 * Takes position, colour, texture and light a piece at a time, and writes each vertex whole in the
 * entity vertex format.
 *
 * <h2>Why it exists: under a shader pack, the trail and the arc drew nothing</h2>
 * <p>Both are Lodestone ribbons in the position-colour-texture-light format, on vanilla's
 * {@code position_color_tex_lightmap} program. Iris replaces most vanilla programs with the pack's own,
 * but not that one — and for any program it does not replace, it switches colour and depth writes off
 * while the world is drawn, so a mod's shader cannot scribble over the pack's buffers. The ribbons were
 * submitted, drawn, and wrote nothing.</p>
 *
 * <p>Under a pack they use the eyes program instead, as the transformation's glow does: Iris replaces it
 * with the pack's own light program, which packs keep to colour alone. That program wants the entity
 * format, and Lodestone only writes the formats it knows, one attribute at a time in the format's order.
 * So Lodestone keeps writing exactly what it always did, into this, and this fills in the overlay and
 * normal the eyes program's format carries and nobody reads.</p>
 *
 * <p>The order the pieces arrive in does not matter; {@link #next} is what writes.</p>
 */
public final class EntityFormatVertexConsumer implements VertexConsumer {

    private final VertexConsumer delegate;

    private float x, y, z;
    private float red = 1.0F, green = 1.0F, blue = 1.0F, alpha = 1.0F;
    private float u, v;
    private int light = 0xF000F0;

    private boolean colorFixed;
    private float fixedRed, fixedGreen, fixedBlue, fixedAlpha;

    public EntityFormatVertexConsumer(VertexConsumer delegate) {
        this.delegate = delegate;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        this.x = (float) x;
        this.y = (float) y;
        this.z = (float) z;
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        this.red = red / 255.0F;
        this.green = green / 255.0F;
        this.blue = blue / 255.0F;
        this.alpha = alpha / 255.0F;
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v) {
        this.light = (u & 0xFFFF) | ((v & 0xFFFF) << 16);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        return this;
    }

    @Override
    public void next() {
        if (colorFixed) {
            delegate.vertex(x, y, z, fixedRed, fixedGreen, fixedBlue, fixedAlpha, u, v,
                    OverlayTexture.DEFAULT_UV, light, 0.0F, 1.0F, 0.0F);
        } else {
            delegate.vertex(x, y, z, red, green, blue, alpha, u, v,
                    OverlayTexture.DEFAULT_UV, light, 0.0F, 1.0F, 0.0F);
        }
    }

    @Override
    public void fixedColor(int red, int green, int blue, int alpha) {
        colorFixed = true;
        fixedRed = red / 255.0F;
        fixedGreen = green / 255.0F;
        fixedBlue = blue / 255.0F;
        fixedAlpha = alpha / 255.0F;
    }

    @Override
    public void unfixColor() {
        colorFixed = false;
    }
}
