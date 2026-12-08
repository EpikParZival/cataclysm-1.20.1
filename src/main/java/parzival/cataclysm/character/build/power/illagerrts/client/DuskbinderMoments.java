package parzival.cataclysm.character.build.power.illagerrts.client;

import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.sorcery.client.SorceryStrokes;
import parzival.cataclysm.client.fx.CataclysmScreenShakeClient;

/**
 * The Duskbinder's spells in Sorcery's strokes (2026-12-08: "U can take all visuals further make it awsome"), over her
 * own ribbons, on the same effect packet: the corruption rolling out in green waves under her sigil with lightning
 * thrown to its edge; the fang's warning, a sigil where the jaws will close; the bite, a flash, rings and the jaws in
 * lightning; a victim dragged under; and a golem taken over, struck by a three-coloured bolt from her.
 */
final class DuskbinderMoments {
    /** Her ward's colours ({@link DuskbinderWardVisuals}). */
    private static final int JADE = 0x40E6A1, GREEN = 0x298B62, GOLD = 0xFCC359, IVORY = 0xFFF0B0;
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private static final Random RANDOM = new Random();
    private static final double RANGE = 64;

    private DuskbinderMoments() {}

    /** One of her effect packets: {@code a} and {@code b} as {@link Duskbinder} sends them. */
    static void play(int kind, Vec3d a, Vec3d b) {
        var client = MinecraftClient.getInstance();
        if (client.gameRenderer == null || client.gameRenderer.getCamera().getPos().squaredDistanceTo(a) > RANGE * RANGE) return;
        ParticlesMode mode = client.options.getParticles().getValue();
        float amount = mode == ParticlesMode.MINIMAL ? 0.3F : mode == ParticlesMode.DECREASED ? 0.6F : 1.0F;
        switch (kind) {
            case Duskbinder.ECLIPSE -> corruption(a, amount);
            case Duskbinder.FANG_WARN -> warning(a, amount);
            case Duskbinder.BITE -> bite(a, amount);
            case Duskbinder.SINK -> {
                SorceryStrokes.flash(a.add(0, 0.5, 0), GREEN, 4, 1.4F);
                for (int i = 0, count = Math.round(10 * amount); i < count; i++)
                    SorceryStrokes.bit(a.add(spread(0.8), 0.6 + RANDOM.nextDouble(), spread(0.8)),
                            new Vec3d(0, -0.12 - RANDOM.nextDouble() * 0.1, 0), i % 2 == 0 ? JADE : GREEN, 0, 8, 1, 0.6F, 0.95F, -1);
            }
            case Duskbinder.TAKEOVER -> takeover(a, b, amount);
            default -> {}
        }
    }

    /** Her corruption: green waves out to its reach under her sigil, rings, lightning to its edge, motes rising. */
    private static void corruption(Vec3d feet, float amount) {
        Vec3d ground = feet.add(0, 0.06, 0), chest = feet.add(0, 1.2, 0);
        SorceryStrokes.flash(chest, IVORY, 5, 2.5F);
        SorceryStrokes.flash(chest, GREEN, 12, 5.0F);
        SorceryStrokes.sigil(ground, UP, GOLD, JADE, 4.5F);
        SorceryStrokes.wave(ground, UP, GREEN, 16, 14);
        SorceryStrokes.wave(ground, UP, JADE, 12, 9);
        SorceryStrokes.ring(chest, UP, GOLD, 0, 3.0F);
        SorceryStrokes.ring(chest, UP, JADE, 3, 6.0F);
        for (int i = 0; i < 6; i++) {
            double angle = i * MathHelper.TAU / 6 + RANDOM.nextDouble() * 0.7, reach = 7 + RANDOM.nextDouble() * 6;
            SorceryStrokes.strike(feet.add(0, 2.2, 0), feet.add(Math.cos(angle) * reach, 0.1, Math.sin(angle) * reach),
                    i % 2 == 0 ? JADE : GREEN, i);
        }
        for (int i = 0, count = Math.round(40 * amount); i < count; i++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU, reach = RANDOM.nextDouble() * 12;
            SorceryStrokes.bit(feet.add(Math.cos(angle) * reach, 0.2, Math.sin(angle) * reach),
                    new Vec3d(spread(0.04), 0.05 + RANDOM.nextDouble() * 0.08, spread(0.04)), i % 3 == 0 ? GOLD : i % 3 == 1 ? JADE : GREEN,
                    -0.002F, 24 + RANDOM.nextInt(16), 1, 0.7F, 0.97F, -1);
        }
        CataclysmScreenShakeClient.addShake(feet, 0.6F, 20, 10);
    }

    /** The fang's warning: her sigil where the jaws will close, rings round it, and light rising off its edge. */
    private static void warning(Vec3d at, float amount) {
        Vec3d ground = at.add(0, 0.05, 0);
        SorceryStrokes.sigil(ground, UP, JADE, GOLD, 2.8F);
        SorceryStrokes.ring(ground, UP, GREEN, 0, 5.6F);
        SorceryStrokes.ring(ground, UP, JADE, 10, 4.0F);
        for (int i = 0, count = Math.round(14 * amount); i < count; i++) {
            double angle = RANDOM.nextDouble() * MathHelper.TAU;
            SorceryStrokes.bit(ground.add(Math.cos(angle) * 2.8, 0, Math.sin(angle) * 2.8), new Vec3d(0, 0.06 + RANDOM.nextDouble() * 0.05, 0),
                    i % 2 == 0 ? JADE : GOLD, 0, 18 + RANDOM.nextInt(6), 1, 0.6F, 0.98F, -1);
        }
    }

    /** The jaws closing: a flash, rings and a wave on the ground, the jaws in lightning, and her colours bursting. */
    private static void bite(Vec3d at, float amount) {
        Vec3d ground = at.add(0, 0.05, 0), mid = at.add(0, 1.0, 0);
        SorceryStrokes.flash(mid, IVORY, 4, 2.6F);
        SorceryStrokes.flash(mid, JADE, 9, 4.0F);
        SorceryStrokes.ring(ground, UP, GOLD, 0, 5.6F);
        SorceryStrokes.ring(ground, UP, JADE, 2, 7.5F);
        SorceryStrokes.wave(ground, UP, GREEN, 10, 4);
        for (int i = 0; i < 4; i++) {
            double angle = i * MathHelper.TAU / 4 + RANDOM.nextDouble() * 0.5;
            SorceryStrokes.strike(at.add(Math.cos(angle) * 2.4, 0.1, Math.sin(angle) * 2.4), at.add(0, 3.2, 0), i % 2 == 0 ? JADE : IVORY);
        }
        SorceryStrokes.burst(mid, JADE, Math.round(24 * amount), 0.35);
        SorceryStrokes.burst(mid, IVORY, Math.round(12 * amount), 0.25);
        CataclysmScreenShakeClient.addShake(at, 0.5F, 14, 6);
    }

    /** A golem taken over: struck by a bolt from her in her three colours, a flash, her sigil under it, a burst. */
    private static void takeover(Vec3d caster, Vec3d golem, float amount) {
        Vec3d from = caster.add(0, 1.6, 0), to = golem.add(0, 1.6, 0);
        SorceryStrokes.strike(from, to, JADE);
        SorceryStrokes.strike(from, to, GREEN, 2);
        SorceryStrokes.strike(from, to, GOLD, 4);
        SorceryStrokes.flash(to, GREEN, 10, 3.5F);
        SorceryStrokes.sigil(golem.add(0, 0.06, 0), UP, JADE, GOLD, 2.4F);
        SorceryStrokes.burst(to, JADE, Math.round(30 * amount), 0.3);
    }

    private static double spread(double size) {
        return (RANDOM.nextDouble() - 0.5) * 2 * size;
    }
}
