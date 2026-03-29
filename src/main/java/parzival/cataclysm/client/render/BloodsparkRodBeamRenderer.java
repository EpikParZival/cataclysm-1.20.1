package parzival.cataclysm.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix4f;
import parzival.cataclysm.item.BloodsparkRodItem;

@Environment(EnvType.CLIENT)
public final class BloodsparkRodBeamRenderer {

    private BloodsparkRodBeamRenderer() {}

    public static void init() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(BloodsparkRodBeamRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || context.matrixStack() == null || context.consumers() == null) {
            return;
        }

        float tickDelta = context.tickDelta();
        Camera camera = context.camera();
        MatrixStack matrices = context.matrixStack();
        VertexConsumer buffer = context.consumers().getBuffer(RenderLayer.getLightning());

        matrices.push();

        for (PlayerEntity player : client.world.getPlayers()) {
            if (!player.isUsingItem()) {
                continue;
            }

            ItemStack activeStack = player.getActiveItem();
            if (!(activeStack.getItem() instanceof BloodsparkRodItem)) {
                continue;
            }

            LivingEntity target = BloodsparkRodItem.findTarget(client.world, player, tickDelta);
            if (target == null || !target.isAlive()) {
                continue;
            }

            Vec3d start = BloodsparkRodItem.getBeamStart(player, tickDelta).subtract(camera.getPos());
            Vec3d end = BloodsparkRodItem.getBeamEnd(target, tickDelta).subtract(camera.getPos());

            long seed = client.world.getTime() + (player.getId() * 341873128712L);
            drawBolt(matrices, buffer, start, end, seed);
        }

        matrices.pop();
    }

    private static void drawBolt(MatrixStack matrices, VertexConsumer buffer, Vec3d start, Vec3d end, long seed) {
        Vec3d delta = end.subtract(start);
        double length = delta.length();

        if (length < 0.001D) {
            return;
        }

        int pointCount = Math.max(8, (int) (length * 1.8D));
        Vec3d[] points = new Vec3d[pointCount + 1];
        points[0] = start;
        points[pointCount] = end;

        Vec3d direction = delta.normalize();
        Vec3d axisA = direction.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
        if (axisA.lengthSquared() < 0.0001D) {
            axisA = direction.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        }
        axisA = axisA.normalize();
        Vec3d axisB = direction.crossProduct(axisA).normalize();

        Random random = Random.create(seed);

        for (int i = 1; i < pointCount; i++) {
            double t = i / (double) pointCount;
            Vec3d base = start.add(delta.multiply(t));

            double envelope = Math.sin(Math.PI * t);
            double jitter = 0.18D * envelope;

            double offA = (random.nextDouble() - 0.5D) * 2.0D * jitter;
            double offB = (random.nextDouble() - 0.5D) * 2.0D * jitter;

            points[i] = base
                    .add(axisA.multiply(offA))
                    .add(axisB.multiply(offB));
        }

        for (int i = 0; i < pointCount; i++) {
            Vec3d a = points[i];
            Vec3d b = points[i + 1];

            // Outer red shell
            drawSegment(matrices, buffer, a, b, 0.095F, 165, 20, 35, 130);

            // Inner purple core
            drawSegment(matrices, buffer, a, b, 0.052F, 175, 70, 255, 220);
        }
    }

    private static void drawSegment(MatrixStack matrices, VertexConsumer buffer, Vec3d start, Vec3d end, float halfWidth,
                                    int r, int g, int b, int a) {
        Vec3d dir = end.subtract(start);
        if (dir.lengthSquared() < 0.000001D) {
            return;
        }

        dir = dir.normalize();

        Vec3d right = dir.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
        if (right.lengthSquared() < 0.0001D) {
            right = dir.crossProduct(new Vec3d(1.0D, 0.0D, 0.0D));
        }
        right = right.normalize().multiply(halfWidth);

        Vec3d up = dir.crossProduct(right).normalize().multiply(halfWidth);

        Matrix4f matrix = matrices.peek().getPositionMatrix();

        addQuad(matrix, buffer,
                start.add(right), start.subtract(right),
                end.subtract(right), end.add(right),
                r, g, b, a
        );

        addQuad(matrix, buffer,
                start.add(up), start.subtract(up),
                end.subtract(up), end.add(up),
                r, g, b, a
        );
    }

    private static void addQuad(Matrix4f matrix, VertexConsumer buffer,
                                Vec3d p1, Vec3d p2, Vec3d p3, Vec3d p4,
                                int r, int g, int b, int a) {
        buffer.vertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, a).next();
        buffer.vertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).color(r, g, b, a).next();
        buffer.vertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).color(r, g, b, a).next();
        buffer.vertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).color(r, g, b, a).next();
    }
}