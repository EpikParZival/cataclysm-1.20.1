package parzival.cataclysm.spin;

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
    private static final Map<UUID, Float> accumulatedYaw = new HashMap<>();
    private static final Map<UUID, Long> lastSpinTime = new HashMap<>();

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
            float deltaYaw = shortestYawDelta(previousYaw, currentYaw);

            if (Math.abs(deltaYaw) > 1) {
                float accumulated = accumulatedYaw.getOrDefault(id, 0f) + Math.abs(deltaYaw);
                accumulatedYaw.put(id, accumulated);
                lastSpinTime.put(id, now);
            }

            // decay if older than 3 seconds
            if (now - lastSpinTime.getOrDefault(id, 0L) > 3000) {
                accumulatedYaw.put(id, 0f);
            }

            lastYaw.put(id, currentYaw);
        }
    }

    private static ActionResult onAttack(PlayerEntity player, net.minecraft.world.World world, Hand hand, net.minecraft.entity.Entity entity, EntityHitResult hitResult) {
        if (!(entity instanceof LivingEntity target)) return ActionResult.PASS;

        UUID id = player.getUuid();
        float accumulated = accumulatedYaw.getOrDefault(id, 0f);

        if (accumulated <= 0) return ActionResult.PASS;

        float knockbackMultiplier = 1.0f + (accumulated / 180f);
        Vec3d direction = target.getPos().subtract(player.getPos()).normalize();
        Vec3d knockback = direction.multiply(0.5 * knockbackMultiplier);

        target.addVelocity(knockback.x, 0.1, knockback.z);
        target.velocityModified = true;

        accumulatedYaw.put(id, 0f);

        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 1f, 1f);

        if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1, target.getZ(), 10 + (int)(accumulated / 10), 0.3, 0.3, 0.3, 0.1);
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
