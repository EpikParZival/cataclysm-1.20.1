package parzival.cataclysm.character.build.power.illagerrts.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.ModelLoader;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.compat.IrisCompat;

/** The animated Minecraft flame wraps the arrowhead, including the front when seen head-on. */
@Environment(EnvType.CLIENT)
public final class IncendiaryArrowFire {
    private static final int SIDES = 4;
    private static final double STEP = 2 * Math.PI / SIDES;
    private static final Vec3d NOSE = new Vec3d(.272, 0, 0);

    public static void draw(PersistentProjectileEntity arrow, float dt, MatrixStack matrices, VertexConsumerProvider buffers) {
        if (IrisCompat.renderingShadowPass()) return;
        matrices.push();
        try {
            // ProjectileEntityRenderer points model-space +X along the velocity. After its scale
            // and translation the metal point ends at +0.225, while the fletching is at -0.675.
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(MathHelper.lerp(dt, arrow.prevYaw, arrow.getYaw()) - 90));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(dt, arrow.prevPitch, arrow.getPitch())));
            float shake = arrow.shake - dt;
            if (shake > 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-MathHelper.sin(shake * 3) * shake));

            Sprite fire = ModelLoader.FIRE_0.getSprite(), alternate = ModelLoader.FIRE_1.getSprite();
            VertexConsumer out = buffers.getBuffer(RenderLayer.getEntityTranslucentEmissive(fire.getAtlasId()));
            double time = (arrow.age + dt) * .28 + arrow.getId() * 2.4;
            double roll = Math.PI / 4 + .07 * Math.sin(time);
            for (int face = 0; face < SIDES; face++) {
                double left = roll + face * STEP, right = left + STEP;
                Sprite sprite = (face & 1) == 0 ? fire : alternate;
                Vec3d baseL = ring(left, .035, .066), baseR = ring(right, .035, .066);
                Vec3d bodyL = belly(left, time), bodyR = belly(right, time);
                Vec3d tipL = tip(left, time), tipR = tip(right, time);
                // Each facet gets a complete width of actual flame pixels. The tip stations
                // share texture coordinates and geometry; the animation is the live block atlas.
                face(out, matrices.peek(), sprite, baseL, baseR, bodyR, bodyL, 15.4, 10.1);
                face(out, matrices.peek(), sprite, bodyL, bodyR, tipR, tipL, 10.1, 3.4);
                face(out, matrices.peek(), sprite, tipL, tipR, NOSE, NOSE, 9, 5);
            }
            // Two small tongues break the silhouette above the metal. Both are anchored to
            // the head and keep their orientation if the camera orbits the arrow.
            for (int i = 0; i < 2; i++) {
                double angle = .34 + i * Math.PI / 2;
                double dx = .075 * Math.cos(angle), dz = .075 * Math.sin(angle);
                double height = .174 + .022 * Math.sin(time + i * 2.5);
                double lean = .012 * Math.cos(time + i);
                face(out, matrices.peek(), i == 0 ? fire : alternate,
                        new Vec3d(.153 - dx, .031, -dz), new Vec3d(.153 + dx, .031, dz),
                        new Vec3d(.143 + dx + lean, height, dz),
                        new Vec3d(.143 - dx + lean, height, -dz), 13.5, 1);
            }
        } finally {
            matrices.pop();
        }
    }

    private static Vec3d ring(double angle, double x, double radius) {
        return new Vec3d(x, Math.cos(angle) * radius, Math.sin(angle) * radius);
    }

    private static Vec3d belly(double angle, double time) {
        return ring(angle, .131 + .012 * Math.sin(time + angle), .117 + .014 * Math.cos(time * 1.3 + angle));
    }

    private static Vec3d tip(double angle, double time) {
        return ring(angle, .233 + .022 * Math.sin(angle * 2 + time), .067 + .012 * Math.sin(time - angle));
    }

    private static void face(VertexConsumer out, MatrixStack.Entry pose, Sprite sprite,
                             Vec3d a, Vec3d b, Vec3d c, Vec3d d, double vBase, double vTip) {
        Vec3d n = b.subtract(a).crossProduct(c.subtract(a)).normalize();
        float left = sprite.getFrameU(.5), right = sprite.getFrameU(15.5);
        float base = sprite.getFrameV(vBase), tip = sprite.getFrameV(vTip);
        vertex(out, pose, a, left, base, n);
        vertex(out, pose, b, right, base, n);
        vertex(out, pose, c, right, tip, n);
        vertex(out, pose, d, left, tip, n);
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry pose, Vec3d p, float u, float v, Vec3d n) {
        out.vertex(pose.getPositionMatrix(), (float) p.x, (float) p.y, (float) p.z)
                .color(255, 255, 255, 255).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(pose.getNormalMatrix(), (float) n.x, (float) n.y, (float) n.z).next();
    }

    private IncendiaryArrowFire() {}
}
