package parzival.cataclysm.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.network.CataclysmScreenShakePacket;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class CataclysmScreenShakeClient {

    private CataclysmScreenShakeClient() {}

    private static final int MAX_SHAKES = 32;

    /** Your requested “int control”. 100 = normal, 50 = half, 200 = double. */
    public static int INTENSITY_PERCENT = 100;

    /** Distance falloff curve (higher = dies faster with distance) */
    private static final float DIST_FALLOFF_EXP = 2.25f;

    /** Safety clamp so you don’t vomit IRL */
    private static final float MAX_INTENSITY = 2.5f;

    private static final List<Shake> SHAKES = new ArrayList<>();

    // store last applied transform so we can undo it at END
    private static float lastTx, lastTy, lastTz;
    private static float lastRx, lastRz;
    private static boolean appliedThisFrame = false;

    public static void init() {
        // Receive shake packets
        ClientPlayNetworking.registerGlobalReceiver(CataclysmScreenShakePacket.ID, (client, handler, buf, responseSender) -> {
            long posLong = buf.readLong();
            float radius = buf.readFloat();
            float strength = buf.readFloat();
            int duration = buf.readVarInt();
            int seed = buf.readInt();

            Vec3d center = Vec3d.ofCenter(net.minecraft.util.math.BlockPos.fromLong(posLong));
            client.execute(() -> addImpulse(center, radius, strength, duration, seed));
        });

        // Age shakes
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());

        // Apply early (stable)
        WorldRenderEvents.START.register(CataclysmScreenShakeClient::applyStart);
        // Undo at end (prevents “water/sky glitches” + matrix leakage)
        WorldRenderEvents.END.register(CataclysmScreenShakeClient::applyEnd);
    }

    public static void addImpulse(Vec3d pos, float radius, float strength, int durationTicks, int seed) {
        if (durationTicks <= 0 || strength <= 0f || radius <= 0f) return;

        if (SHAKES.size() >= MAX_SHAKES) SHAKES.remove(0);

        long s = ((long) seed << 32) ^ Double.doubleToLongBits(pos.x) ^ Double.doubleToLongBits(pos.z);
        SHAKES.add(new Shake(pos, strength, radius, durationTicks, 0, s));
    }

    // optional alias
    public static void addShake(Vec3d pos, float strength, float radius, int durationTicks) {
        addImpulse(pos, radius, strength, durationTicks, (int) (System.nanoTime() & 0x7fffffff));
    }

    private static void tick() {
        if (SHAKES.isEmpty()) return;

        for (Iterator<Shake> it = SHAKES.iterator(); it.hasNext();) {
            Shake s = it.next();
            s.age++;
            if (s.age >= s.duration) it.remove();
        }
    }

    private static void applyStart(WorldRenderContext ctx) {
        appliedThisFrame = false;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        if (SHAKES.isEmpty()) return;
        if (mc.isPaused()) return;

        final float tickDelta = ctx.tickDelta();
        final Vec3d camPos = mc.gameRenderer.getCamera().getPos();

        float intensity = 0f;

        for (Shake s : SHAKES) {
            double d = camPos.distanceTo(s.pos);
            if (d >= s.radius) continue;

            float distMul = 1.0f - (float) (d / (double) s.radius);
            distMul = (float) Math.pow(distMul, DIST_FALLOFF_EXP);

            float life = (s.age + tickDelta) / (float) s.duration; // 0..1
            float env = 1.0f - life;
            env = env * env;

            intensity += s.strength * distMul * env;
        }

        if (intensity <= 0.0001f) return;

        // apply your integer multiplier
        float mult = MathHelper.clamp(INTENSITY_PERCENT / 100.0f, 0.0f, 5.0f);
        intensity *= mult;

        intensity = MathHelper.clamp(intensity, 0.0f, MAX_INTENSITY);

        float t = (mc.world.getTime() + tickDelta) * (10.0f + intensity * 22.0f);

        double seedA = seedMix(0);
        double seedB = seedMix(1);
        double seedC = seedMix(2);

        float nx = (float) (Math.sin(t * 0.90 + seedA) + Math.sin(t * 1.70 + seedB)) * 0.5f;
        float ny = (float) (Math.cos(t * 1.10 + seedB) + Math.sin(t * 1.30 + seedC)) * 0.5f;
        float nz = (float) (Math.sin(t * 0.75 + seedC) + Math.cos(t * 1.55 + seedA)) * 0.5f;

        lastTx = nx * 0.035f * intensity;
        lastTy = ny * 0.028f * intensity;
        lastTz = nz * 0.035f * intensity;

        lastRx = nx * 1.25f * intensity;
        lastRz = nz * 1.55f * intensity;

        MatrixStack ms = ctx.matrixStack();

        // apply
        ms.translate(lastTx, lastTy, lastTz);
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(lastRx));
        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(lastRz));

        appliedThisFrame = true;
    }

    private static void applyEnd(WorldRenderContext ctx) {
        if (!appliedThisFrame) return;

        // undo in reverse order (inverse rotations then inverse translation)
        MatrixStack ms = ctx.matrixStack();

        ms.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-lastRz));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-lastRx));
        ms.translate(-lastTx, -lastTy, -lastTz);

        appliedThisFrame = false;
    }

    /**
     * {@code relative} (from the camera) moved to where it must be drawn this frame to come out where it
     * would without the shake: for what is held still on screen while the world shakes, as your own hand
     * is. The shake is the world matrix's translation, then its x and z turns, so this undoes them in the
     * other order.
     */
    public static org.joml.Vector3f unshaken(org.joml.Vector3f relative) {
        if (!appliedThisFrame) return relative;
        relative.sub(lastTx, lastTy, lastTz);
        relative.rotate(RotationAxis.POSITIVE_X.rotationDegrees(-lastRx));
        relative.rotate(RotationAxis.POSITIVE_Z.rotationDegrees(-lastRz));
        return relative;
    }

    private static double seedMix(int salt) {
        long s = 0L;
        for (Shake sh : SHAKES) s ^= sh.seed + (salt * 0x9E3779B97F4A7C15L);
        return (double) ((s >>> 11) & 0xFFFF) / 64.0;
    }

    private static final class Shake {
        private final Vec3d pos;
        private final float strength;
        private final float radius;
        private final int duration;
        private int age;
        private final long seed;

        private Shake(Vec3d pos, float strength, float radius, int duration, int age, long seed) {
            this.pos = pos;
            this.strength = strength;
            this.radius = radius;
            this.duration = duration;
            this.age = age;
            this.seed = seed;
        }
    }
}
