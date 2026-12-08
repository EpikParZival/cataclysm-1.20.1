package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryStrokes;

/**
 * The Beast Tamer's roars and staggers in Sorcery's strokes (2026-12-08: "U can take all visuals further make it
 * awsome"), over the pressure shell and the dust: a roar throws rings off ahead of the beast's mouth with a flash and a
 * spray of light, and rolls waves out over the ground to its reach; whoever it staggers wears Sorcery's stun rings for
 * as long. In the pale sand of the stagger's own colour ({@code RavagerStun}) and bone white.
 */
final class BeastMoments {
    private static final int SAND = 0xDBCFA6, BONE = 0xFFF4DC;
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private static final Random RANDOM = new Random();
    private static final double RANGE = 80;

    private BeastMoments() {}

    /** A beast's roar, {@code radius} across the ground from its feet, from its mouth ahead on {@code yaw}. */
    static void roar(Entity beast, double radius) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(beast.getPos()) > RANGE * RANGE) return;
        float amount = amount(client);
        Vec3d ahead = Vec3d.fromPolar(0, beast.getHeadYaw());
        Vec3d mouth = beast.getEyePos().add(ahead.multiply(beast.getWidth() * 0.6));
        Vec3d ground = beast.getPos().add(0, 0.06, 0);
        SorceryStrokes.flash(mouth, BONE, 4, 2.0F);
        SorceryStrokes.flash(mouth, SAND, 8, 3.2F);
        SorceryStrokes.ring(mouth, ahead, BONE, 0, 2.4F);
        SorceryStrokes.ring(mouth.add(ahead.multiply(1.2)), ahead, SAND, 2, 4.0F);
        SorceryStrokes.ring(mouth.add(ahead.multiply(2.6)), ahead, BONE, 4, 6.0F);
        SorceryStrokes.wave(ground, UP, SAND, 14, (float) radius);
        SorceryStrokes.wave(ground, UP, BONE, 10, (float) (radius * 0.6));
        for (int i = 0, count = Math.round(30 * amount); i < count; i++) {
            Vec3d spray = ahead.multiply(0.35 + RANDOM.nextDouble() * 0.35)
                    .add((RANDOM.nextDouble() - 0.5) * 0.4, (RANDOM.nextDouble() - 0.3) * 0.25, (RANDOM.nextDouble() - 0.5) * 0.4);
            SorceryStrokes.bit(mouth, spray, i % 2 == 0 ? SAND : BONE, 0.01F, 10 + RANDOM.nextInt(8), i % 4 == 0 ? 2 : 1, 0.8F, 0.88F, -1);
        }
    }

    /** A rider's roar from the ground at {@code at}: the waves and a flash, without a beast to face. */
    static void shockwave(Vec3d at, double radius) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(at) > RANGE * RANGE) return;
        Vec3d ground = at.add(0, 0.06, 0);
        SorceryStrokes.flash(ground.add(0, 1.0, 0), SAND, 6, 2.6F);
        SorceryStrokes.ring(ground.add(0, 0.6, 0), UP, BONE, 0, 2.0F);
        SorceryStrokes.wave(ground, UP, SAND, 14, (float) radius);
        SorceryStrokes.wave(ground, UP, BONE, 10, (float) (radius * 0.6));
    }

    /** Staggered by a roar: Sorcery's stun on them, its rings round them, for {@code ticks}. */
    static void staggered(Entity entity, int ticks) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(entity.getPos()) > RANGE * RANGE) return;
        SorceryStrokes.stunned(entity, SAND, BONE, ticks);
    }

    private static float amount(MinecraftClient client) {
        ParticlesMode mode = client.options.getParticles().getValue();
        return mode == ParticlesMode.MINIMAL ? 0.3F : mode == ParticlesMode.DECREASED ? 0.6F : 1.0F;
    }
}
