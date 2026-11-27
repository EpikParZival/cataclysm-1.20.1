package parzival.cataclysm.character.type.illager.ability;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.event.GameEvent;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;

/** Arch-Illager mount controls. The server derives the mount, victim and effects. */
public final class RavagerRiding {
    public static final Identifier ACTION_PACKET = Cataclysm.id("ravager_action");
    public static final Identifier ROAR_ANIMATION_PACKET = Cataclysm.id("ravager_roar_animation");
    public static final byte BITE = 0;
    public static final byte ROAR = 1;
    public static final byte CHARGE = 2;
    public static final double ROAR_RADIUS = 10.0;
    public static final int ROAR_DURATION = 40;

    private static final double BITE_REACH = 4.0;

    private RavagerRiding() {}

    public static void register() {
        RavagerStun.register();RavagerImpact.register();
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(entity instanceof RavagerEntity ravager) || hand != Hand.MAIN_HAND
                    || player.isSneaking() || player.hasVehicle() || ravager.hasPassengers()
                    || !ravager.isAlive() || !isOwnerWithBook(player)) {
                return ActionResult.PASS;
            }
            if (world.isClient) return ActionResult.SUCCESS;
            return tryMount((ServerPlayerEntity) player, ravager) ? ActionResult.SUCCESS : ActionResult.PASS;
        });

        ServerPlayNetworking.registerGlobalReceiver(ACTION_PACKET, (server, player, handler, buf, sender) -> {
            if (buf.readableBytes() != 1) return;
            byte action = buf.readByte();
            if (action != BITE && action != ROAR && action != CHARGE) return;
            server.execute(() -> useAbility(player, action));
        });
    }

    /** Legacy API name: ownership now means wearing the actual Illager character book. */
    public static boolean isOwnerWithBook(@Nullable PlayerEntity player) {
        return parzival.cataclysm.character.type.illager.IllagerBook.isWearing(player);
    }

    @Nullable
    public static PlayerEntity getRider(RavagerEntity ravager) {
        return ravager.getFirstPassenger() instanceof PlayerEntity player && isOwnerWithBook(player)
                ? player : null;
    }

    public static boolean tryMount(ServerPlayerEntity player, RavagerEntity ravager) {
        if (!isOwnerWithBook(player) || player.hasVehicle() || player.isSneaking()
                || !ravager.isAlive() || ravager.hasPassengers() || ravager.isAiDisabled()
                || player.getWorld() != ravager.getWorld() || player.squaredDistanceTo(ravager) > 36.0) {
            return false;
        }
        if (!player.startRiding(ravager)) return false;
        ravager.setTarget(null);
        ravager.getNavigation().stop();
        return true;
    }

    /** Returns whether an authorised request passed its per-mount cooldown. */
    public static boolean useAbility(ServerPlayerEntity player, byte action) {
        if (!(player.getVehicle() instanceof RavagerEntity ravager) || !ravager.isAlive()
                || getRider(ravager) != player || player.isRemoved()) return false;
        RavagerMountControl control = (RavagerMountControl) ravager;
        if (action == CHARGE) return control.cataclysm$beginCharge();
        if (action == BITE) return control.cataclysm$bite(findBiteTarget(player, ravager));
        if (action != ROAR || !control.cataclysm$beginRoar()) return false;

        applyRoar(player, ravager);
        ravager.playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.0F, 1.0F);
        ravager.emitGameEvent(GameEvent.ENTITY_ROAR);
        ServerWorld world = player.getServerWorld();
        Vec3d center = ravager.getBoundingBox().getCenter();
        world.spawnParticles(ParticleTypes.POOF, center.x, center.y, center.z, 40, 1.0, 0.5, 1.0, 0.08);

        broadcastRoarAnimation(ravager);
        return true;
    }

    public static void broadcastRoarAnimation(RavagerEntity ravager) {
        Set<ServerPlayerEntity> viewers = new HashSet<>(PlayerLookup.tracking(ravager));
        if (getRider(ravager) instanceof ServerPlayerEntity player) viewers.add(player);
        for (ServerPlayerEntity viewer : viewers) {
            if (!ServerPlayNetworking.canSend(viewer, ROAR_ANIMATION_PACKET)) continue;
            PacketByteBuf packet = PacketByteBufs.create();
            packet.writeVarInt(ravager.getId());
            packet.writeFloat(((RavagerMountControl)ravager).cataclysm$isCharging()?3.0F:(float)ROAR_RADIUS);
            ServerPlayNetworking.send(viewer, ROAR_ANIMATION_PACKET, packet);
        }
    }

    private static void applyRoar(ServerPlayerEntity rider, RavagerEntity ravager) {
        for (LivingEntity target : rider.getServerWorld().getEntitiesByClass(LivingEntity.class,
                ravager.getBoundingBox().expand(ROAR_RADIUS), target -> target.isAlive()
                        && !target.isSpectator() && target != rider && target != ravager
                        && target.squaredDistanceTo(ravager) <= ROAR_RADIUS * ROAR_RADIUS)) {
            target.addStatusEffect(new StatusEffectInstance(RavagerStun.EFFECT,ROAR_DURATION,0,false,false,true),rider);
            if (target instanceof PlayerEntity other
                    && (!rider.getServer().isPvpEnabled() || !rider.shouldDamagePlayer(other))) continue;
            target.damage(ravager.getDamageSources().mobAttack(ravager), 6.0F);
            // Match vanilla ravager knockback, using the ability's ten-block radius.
            double dx = target.getX() - ravager.getX();
            double dz = target.getZ() - ravager.getZ();
            double distanceSquared = Math.max(dx * dx + dz * dz, 0.001);
            target.addVelocity(dx / distanceSquared * 4.0, 0.2, dz / distanceSquared * 4.0);
            target.velocityModified = true;
        }
    }

    @Nullable
    private static LivingEntity findBiteTarget(ServerPlayerEntity rider, RavagerEntity ravager) {
        // A short frontal bite: server-side range, facing and visibility checks prevent remote hits.
        Vec3d facing = Vec3d.fromPolar(0.0F, rider.getYaw());
        return rider.getServerWorld().getEntitiesByClass(LivingEntity.class,
                        ravager.getBoundingBox().expand(BITE_REACH), target -> {
                            if (target == rider || target == ravager || !target.isAlive() || target.isSpectator()
                                    || target.squaredDistanceTo(ravager) > BITE_REACH * BITE_REACH
                                    || !ravager.canSee(target)) return false;
                            if (target instanceof PlayerEntity other
                                    && (!rider.getServer().isPvpEnabled() || !rider.shouldDamagePlayer(other))) return false;
                            Vec3d offset = target.getPos().subtract(ravager.getPos()).multiply(1.0, 0.0, 1.0);
                            return offset.lengthSquared() < 0.01 || facing.dotProduct(offset.normalize()) >= 0.5;
                        })
                .stream().min(Comparator.comparingDouble(ravager::squaredDistanceTo)).orElse(null);
    }
}
