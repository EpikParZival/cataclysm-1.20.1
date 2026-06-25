package parzival.cataclysm.quirks;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class SpinKnockbackHandler {

    private static final Map<UUID, Float> lastYaw = new HashMap<>();
    private static final Map<UUID, Integer> spinSteps = new HashMap<>();
    private static final Map<UUID, Long> lastSpinTime = new HashMap<>();

    private static final float SPIN_STEP_DEGREES = 22.5f;

    private static final float KNOCKBACK_PER_STEP = 0.2f;

    private static final long SPIN_TIMEOUT_MS = 650;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(SpinKnockbackHandler::onTick);
        AttackEntityCallback.EVENT.register(SpinKnockbackHandler::onAttack);
    }

    private static void onTick(MinecraftServer server) {
        long now = System.currentTimeMillis();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID id = player.getUuid();
            float currentYaw = normalizeYaw(player.getYaw());
            float previousYaw = lastYaw.getOrDefault(id, currentYaw);
            float deltaYaw = Math.abs(shortestYawDelta(previousYaw, currentYaw));

            if (deltaYaw >= SPIN_STEP_DEGREES) {
                int stepsGained = (int) (deltaYaw / SPIN_STEP_DEGREES);
                int totalSteps = spinSteps.getOrDefault(id, 0) + stepsGained;
                spinSteps.put(id, totalSteps);
                lastSpinTime.put(id, now);
            }

            if (now - lastSpinTime.getOrDefault(id, 0L) > SPIN_TIMEOUT_MS) {
                spinSteps.put(id, 0);
            }

            lastYaw.put(id, currentYaw);
        }
    }

    private static ActionResult onAttack(PlayerEntity player, net.minecraft.world.World world, Hand hand, net.minecraft.entity.Entity entity, EntityHitResult hitResult) {
        if (!(entity instanceof LivingEntity target)) return ActionResult.PASS;

        UUID id = player.getUuid();
        long now = System.currentTimeMillis();

        if (now - lastSpinTime.getOrDefault(id, 0L) > SPIN_TIMEOUT_MS) {
            spinSteps.put(id, 0);
        }

        int steps = spinSteps.getOrDefault(id, 0);
        if (steps <= 0) return ActionResult.PASS;

        float knockbackMultiplier = 1.0f + (steps * KNOCKBACK_PER_STEP);

        Vec3d direction = target.getPos().subtract(player.getPos()).normalize();
        Vec3d knockback = direction.multiply(0.5 * knockbackMultiplier);

        target.addVelocity(knockback.x, 0.1, knockback.z);
        target.velocityModified = true;

        spinSteps.put(id, 0);

        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1f, 1f);

        if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(
                    ParticleTypes.CRIT,
                    target.getX(),
                    target.getY() + 1,
                    target.getZ(),
                    10 + (steps * 2),
                    0.3, 0.3, 0.3,
                    0.1
            );
        }

        return ActionResult.PASS;
    }

    private static float normalizeYaw(float yaw) {
        return (yaw % 360 + 360) % 360;
    }

    private static float shortestYawDelta(float from, float to) {
        float delta = to - from;
        if (delta > 180) delta -= 360;
        if (delta < -180) delta += 360;
        return delta;
    }
}
