package parzival.cataclysm.dreamscape.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A scene's sky: its sun, its moons and its stars, which are the scene's and nobody else's.
 *
 * <p>In a dream world vanilla's own sun, moon and stars are not drawn, and neither is anything a sky mod
 * draws in their place ({@code WorldRendererDreamSkyMixin}). These are drawn instead, at the point in
 * vanilla's sky pass where the moon would have been, so a shader pack still takes them for the sky. Where
 * they go is worked out from the camera and the time alone — not from the matrices the pass hands over,
 * which a sky mod may have turned to somewhere else (Astrocraft turns them to a real sky).</p>
 */
public final class DreamSky {

    private static final Identifier SUN = new Identifier("textures/environment/sun.png");
    private static final Identifier MOON_PHASES = new Identifier("textures/environment/moon_phases.png");

    /**
     * A moon, from vanilla's moon sheet. {@code lead} is how far along the sky's path it sits from where
     * vanilla's moon would be, in degrees, negative to the east; {@code tilt} moves it off that path,
     * positive to the south. At a fixed midnight 0, 0 is straight overhead.
     */
    public record Moon(float lead, float tilt, float size, int phase, float red, float green, float blue) {
        public static Moon of(float lead, float tilt, float size, int phase) {
            return new Moon(lead, tilt, size, phase, 1.0F, 1.0F, 1.0F);
        }
    }

    public record Sky(boolean sun, boolean stars, List<Moon> moons) {
    }

    private static final Map<RegistryKey<World>, Sky> BY_WORLD = new HashMap<>();

    private DreamSky() {
    }

    public static void register(RegistryKey<World> world, Sky sky) {
        BY_WORLD.put(world, sky);
    }

    @Nullable
    public static Sky of(@Nullable ClientWorld world) {
        return world == null ? null : BY_WORLD.get(world.getRegistryKey());
    }

    /**
     * @param camera the sky pass's matrix as it came in: the camera's turn and nothing else
     * @param fog    the pass's fog callback, put back after the stars as vanilla does
     */
    public static void draw(Sky sky, Matrix4f camera, Matrix4f projection, ClientWorld world, float tickDelta,
                            VertexBuffer stars, Runnable fog) {
        float angle = world.getSkyAngle(tickDelta);
        Matrix4f turned = new Matrix4f(camera)
                .rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-90.0F))
                .rotate(RotationAxis.POSITIVE_X.rotationDegrees(angle * 360.0F));
        float clear = 1.0F - world.getRainGradient(tickDelta);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ZERO);

        if (sky.stars()) {
            // Vanilla's own brightness, worked out here: a sky mod may have replaced the world's.
            float dark = MathHelper.clamp(1.0F - (MathHelper.cos(angle * MathHelper.TAU) * 2.0F + 0.25F), 0.0F, 1.0F);
            float brightness = dark * dark * 0.5F * clear;
            if (brightness > 0.0F) {
                RenderSystem.setShaderColor(brightness, brightness, brightness, brightness);
                BackgroundRenderer.clearFog();
                stars.bind();
                stars.draw(turned, projection, GameRenderer.getPositionProgram());
                VertexBuffer.unbind();
                fog.run();
            }
        }

        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        if (sky.sun()) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, clear);
            RenderSystem.setShaderTexture(0, SUN);
            quad(turned, 30.0F, 100.0F, 0.0F, 0.0F, 1.0F, 1.0F);
        }

        RenderSystem.setShaderTexture(0, MOON_PHASES);
        for (Moon moon : sky.moons()) {
            RenderSystem.setShaderColor(moon.red(), moon.green(), moon.blue(), clear);
            Matrix4f placed = new Matrix4f(turned)
                    .rotate(RotationAxis.POSITIVE_X.rotationDegrees(moon.lead()))
                    .rotate(RotationAxis.POSITIVE_Z.rotationDegrees(moon.tilt()));
            // The phases are a four-by-two sheet, read as vanilla reads it.
            int column = moon.phase() % 4;
            int row = moon.phase() / 4 % 2;
            quad(placed, moon.size(), -100.0F, (column + 1) / 4.0F, (row + 1) / 2.0F, column / 4.0F, row / 2.0F);
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, clear);
    }

    /** A square {@code size} each way from its middle, {@code height} along the sky's up, as vanilla draws them. */
    private static void quad(Matrix4f matrix, float size, float height, float u0, float v0, float u1, float v1) {
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        if (height > 0.0F) {
            buffer.vertex(matrix, -size, height, -size).texture(u0, v0).next();
            buffer.vertex(matrix, size, height, -size).texture(u1, v0).next();
            buffer.vertex(matrix, size, height, size).texture(u1, v1).next();
            buffer.vertex(matrix, -size, height, size).texture(u0, v1).next();
        } else {
            buffer.vertex(matrix, -size, height, size).texture(u0, v0).next();
            buffer.vertex(matrix, size, height, size).texture(u1, v0).next();
            buffer.vertex(matrix, size, height, -size).texture(u1, v1).next();
            buffer.vertex(matrix, -size, height, -size).texture(u0, v1).next();
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }
}
