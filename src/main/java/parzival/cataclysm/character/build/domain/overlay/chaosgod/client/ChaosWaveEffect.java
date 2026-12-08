package parzival.cataclysm.character.build.domain.overlay.chaosgod.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import parzival.cataclysm.character.build.domain.overlay.chaosgod.ChaosMorph;

/**
 * Kjenta's shockwave, drawn: a glitching explosion in the look of her transformation.
 *
 * <p>An expanding shell of loose purple and magenta pixels, thrown into a new arrangement every two
 * ticks and stuttering in brightness as chaos's edge does, with a denser flat ring through her middle
 * for the front of the blast. It reaches the wave's full radius in under half a second and fades out
 * over the next few ticks. Drawn on the additive layer lightning uses, so it glows and shader packs
 * know what to do with it; a few vanilla particles are thrown out with it for texture.</p>
 */
public final class ChaosWaveEffect {

    private record Wave(double x, double y, double z, float radius, int seed, long start) {
    }

    private static final List<Wave> WAVES = new ArrayList<>();

    private static final int LIFE_TICKS = 16;
    private static final int GROW_TICKS = 9;
    private static final int SHELL_PIXELS = 520;
    private static final int RING_PIXELS = 300;

    private static final float[] PURPLE = {0.78F, 0.47F, 1.0F};
    private static final float[] MAGENTA = {1.0F, 0.24F, 0.94F};

    private ChaosWaveEffect() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ChaosMorph.WAVE, (client, handler, buf, sender) -> {
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            float radius = buf.readFloat();
            int seed = buf.readInt();
            client.execute(() -> {
                if (client.world == null) return;
                WAVES.add(new Wave(x, y, z, radius, seed, client.world.getTime()));
                burst(client, x, y, z, radius, seed);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> WAVES.clear());
        WorldRenderEvents.AFTER_ENTITIES.register(ChaosWaveEffect::render);
    }

    /** Particles thrown outward from the middle, for texture under the pixels. */
    private static void burst(MinecraftClient client, double x, double y, double z, float radius, int seed) {
        for (int i = 0; i < 70; i++) {
            Vector3f out = direction(hash(seed, i * 97));
            float speed = radius * (0.08F + 0.1F * unit(hash(seed, i * 97 + 1)));
            client.world.addParticle(i % 3 == 0 ? ParticleTypes.WITCH : ParticleTypes.REVERSE_PORTAL,
                    x, y, z, out.x * speed, out.y * speed * 0.5F, out.z * speed);
        }
    }

    private static void render(WorldRenderContext context) {
        if (WAVES.isEmpty() || context.consumers() == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;

        long now = client.world.getTime();
        float tickDelta = context.tickDelta();
        Vec3d camera = context.camera().getPos();
        Quaternionf rotation = context.camera().getRotation();
        Vector3f side = new Vector3f(1.0F, 0.0F, 0.0F).rotate(rotation);
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(rotation);
        Matrix4f matrix = context.matrixStack().peek().getPositionMatrix();
        VertexConsumer buffer = context.consumers().getBuffer(RenderLayer.getLightning());

        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            Wave wave = it.next();
            float age = now - wave.start() + tickDelta;
            if (age > LIFE_TICKS || age < 0.0F) {
                it.remove();
                continue;
            }

            float grown = Math.min(1.0F, age / GROW_TICKS);
            float radius = wave.radius() * (1.0F - (1.0F - grown) * (1.0F - grown) * (1.0F - grown));
            float fade = age <= GROW_TICKS ? 1.0F : 1.0F - (age - GROW_TICKS) / (LIFE_TICKS - GROW_TICKS);
            int roll = (int) (age / 2.0F);
            // The whole wave stutters as one, per roll, as chaos's glow does.
            float stutter = 0.55F + 0.45F * unit(hash(wave.seed() ^ 0x5F3759DF, roll));

            float ox = (float) (wave.x() - camera.x);
            float oy = (float) (wave.y() - camera.y);
            float oz = (float) (wave.z() - camera.z);

            for (int i = 0; i < SHELL_PIXELS + RING_PIXELS; i++) {
                int h = hash(wave.seed() + roll * 7919, i);
                boolean ring = i >= SHELL_PIXELS;
                Vector3f out = ring ? flat(h) : direction(h);
                // Ragged rather than a clean sphere: each pixel a little in front of or behind the front.
                float at = radius + (unit(hash(h, 11)) - 0.5F) * (ring ? 0.8F : 1.4F);
                float size = (ring ? 0.1F : 0.07F) + 0.1F * unit(hash(h, 13));
                float glow = (0.35F + 0.65F * unit(hash(h, 17))) * fade * stutter * (ring ? 1.0F : 0.75F);
                float[] colour = unit(hash(h, 19)) < 0.55F ? PURPLE : MAGENTA;

                pixel(buffer, matrix, ox + out.x * at, oy + out.y * at, oz + out.z * at, side, up, size,
                        colour, glow);
            }
        }
    }

    /** One square of light facing the camera, both ways round so no culling can drop it. */
    private static void pixel(VertexConsumer buffer, Matrix4f matrix, float x, float y, float z,
                              Vector3f side, Vector3f up, float size, float[] colour, float alpha) {
        float sx = side.x * size, sy = side.y * size, sz = side.z * size;
        float ux = up.x * size, uy = up.y * size, uz = up.z * size;
        float r = colour[0], g = colour[1], b = colour[2];

        buffer.vertex(matrix, x - sx - ux, y - sy - uy, z - sz - uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x + sx - ux, y + sy - uy, z + sz - uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x + sx + ux, y + sy + uy, z + sz + uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x - sx + ux, y - sy + uy, z - sz + uz).color(r, g, b, alpha).next();

        buffer.vertex(matrix, x - sx + ux, y - sy + uy, z - sz + uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x + sx + ux, y + sy + uy, z + sz + uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x + sx - ux, y + sy - uy, z + sz - uz).color(r, g, b, alpha).next();
        buffer.vertex(matrix, x - sx - ux, y - sy - uy, z - sz - uz).color(r, g, b, alpha).next();
    }

    /** A direction spread evenly over a sphere. */
    private static Vector3f direction(int h) {
        float around = unit(h) * MathHelper.TAU;
        float height = unit(hash(h, 7)) * 2.0F - 1.0F;
        float across = MathHelper.sqrt(1.0F - height * height);
        return new Vector3f(across * MathHelper.cos(around), height, across * MathHelper.sin(around));
    }

    /** A direction round the level ring, barely lifted off it. */
    private static Vector3f flat(int h) {
        float around = unit(h) * MathHelper.TAU;
        return new Vector3f(MathHelper.cos(around), (unit(hash(h, 7)) - 0.5F) * 0.08F, MathHelper.sin(around));
    }

    private static int hash(int a, int b) {
        int h = a * 0x9E3779B9 + b * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return h;
    }

    private static float unit(int hash) {
        return (hash & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
