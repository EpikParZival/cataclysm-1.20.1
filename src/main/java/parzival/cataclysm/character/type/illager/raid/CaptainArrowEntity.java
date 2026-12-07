package parzival.cataclysm.character.type.illager.raid;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.enchantment.ProtectionEnchantment;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.IllusionerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.explosion.Explosion;
import parzival.cataclysm.character.type.illager.rts.RaidAftermath;

public final class CaptainArrowEntity extends ProjectileEntity {
    private static final TrackedData<Boolean> FINISHER =
            DataTracker.registerData(CaptainArrowEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Boolean> WARD =
            DataTracker.registerData(CaptainArrowEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    public static final double SMALL_BURST_RADIUS = 2.75;
    public static final double WARD_SPEED = 1.50, VOLLEY_SPEED = 1.55, GREAT_SPEED = 2.05;
    private int remaining = 30;

    public CaptainArrowEntity(EntityType<? extends CaptainArrowEntity> type, World world) { super(type, world); }
    @Override protected void initDataTracker() { dataTracker.startTracking(FINISHER, false); dataTracker.startTracking(WARD, false); }
    public boolean finisher() { return dataTracker.get(FINISHER); }

    public boolean ward() { return dataTracker.get(WARD); }

    void launchWard(IllusionerEntity caster, Vec3d from, Vec3d to) {
        dataTracker.set(WARD, true);
        launch(caster, from, to, false);
    }

    void launch(IllusionerEntity caster, Vec3d from, Vec3d to, boolean large) {
        setOwner(caster);
        setPosition(from);
        dataTracker.set(FINISHER, large);
        double speed = large ? GREAT_SPEED : ward() ? WARD_SPEED : VOLLEY_SPEED;
        Vec3d delta = to.subtract(from);
        remaining = Math.max(1, (int) Math.ceil(delta.length() / speed));
        setVelocity(delta.multiply(1.0 / remaining));
        ProjectileUtil.setRotationFromVelocity(this, 1);
    }

    @Override public void tick() {
        super.tick();
        if (getWorld() instanceof ServerWorld world) {
            if (!(getOwner() instanceof IllusionerEntity caster) || !caster.isAlive() || StarfallLastStand.active(caster) || RaidAftermath.active(caster)) {
                discard();
                return;
            }
            HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
            if (hit.getType() != HitResult.Type.MISS) {
                if (ward()) {
                    if (hit instanceof net.minecraft.util.hit.EntityHitResult entityHit
                            && entityHit.getEntity() instanceof LivingEntity living && StarfallTargets.canEngage(caster, living))
                        living.damage(getDamageSources().indirectMagic(this, caster), 5.0F);
                    discard();
                    return;
                }
                Vec3d center = hit.getPos();
                if (hit instanceof BlockHitResult block) {
                    // Start exposure rays on the struck side of the block, never inside its collider.
                    center = center.add(Vec3d.of(block.getSide().getVector()).multiply(0.035));
                }
                impact(world, caster, center);
                return;
            }
            if (--remaining <= 0) {
                if (ward()) discard();
                else impact(world, caster, getPos().add(getVelocity()));
                return;
            }
        }
        setPosition(getPos().add(getVelocity()));
    }

    @Override protected boolean canHit(Entity entity) {
        return super.canHit(entity) && entity instanceof LivingEntity living && getOwner() instanceof IllusionerEntity caster
                && (ward() ? StarfallTargets.canEngage(caster, living) : StarfallTargets.canHit(caster, living));
    }

    private void impact(ServerWorld world, IllusionerEntity caster, Vec3d center) {
        boolean large = finisher();
        double radius = large ? IllusionerCaptain.BURST_RADIUS : SMALL_BURST_RADIUS;
        setPosition(center); // The vanilla shield test uses the direct source's position.
        DamageSource source = getDamageSources().explosion(this, caster);
        for (LivingEntity victim : world.getEntitiesByClass(LivingEntity.class, Box.of(center, radius * 2, radius * 2, radius * 2),
                target -> StarfallTargets.canHit(caster, target))) {
            double distance = Math.sqrt(victim.getBoundingBox().squaredMagnitude(center));
            if (distance >= radius) continue;
            double power = (1 - distance / radius) * Explosion.getExposure(center, victim);
            if (power <= 0) continue;
            float damage = (float) ((large ? 18 : 7) * power * (0.65 + 0.35 * power));
            if (damageBlast(victim, source, damage, large)) {
                Vec3d offset = victim.getBoundingBox().getCenter().subtract(center);
                if (offset.horizontalLengthSquared() < 1E-6) offset = getVelocity();
                if (offset.horizontalLengthSquared() > 1E-6)
                    victim.takeKnockback(ProtectionEnchantment.transformExplosionKnockback(victim, (large ? 0.95 : 0.42) * power),
                            -offset.x, -offset.z);
            }
        }
        world.emitGameEvent(caster, GameEvent.EXPLODE, center);
        if (large) {
            world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.65F, 0.86F);
            world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.HOSTILE, 1.35F, 1.44F);
            world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_BEACON_DEACTIVATE, SoundCategory.HOSTILE, 0.85F, 1.18F);
        } else {
            world.playSound(null, center.x, center.y, center.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.60F, 1.64F);
            world.playSound(null, center.x, center.y, center.z, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.HOSTILE, 0.78F, 1.35F);
        }
        IllusionerCaptain.sendBurst(world, center, large);
        discard();
    }

    private static boolean damageBlast(LivingEntity victim, DamageSource source, float damage, boolean finisher) {
        DamageSource previous = victim.getRecentDamageSource();
        if (!finisher || victim.timeUntilRegen <= 10 || previous == null
                || !(previous.getSource() instanceof CaptainArrowEntity earlier) || earlier.finisher()) {
            return victim.damage(source, damage);
        }
        // An ordinary volley explosion must not absorb the finale. Do not clear immunity from other sources.
        // Vanilla still handles shields, resistance, creative immunity and explosion enchantments.
        int oldCooldown = victim.timeUntilRegen;
        try {
            victim.timeUntilRegen = 0;
            return victim.damage(source, damage);
        } finally {
            victim.timeUntilRegen = Math.max(oldCooldown, victim.timeUntilRegen);
        }
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putBoolean("Finisher", finisher());
        nbt.putBoolean("Ward", ward());
        nbt.putInt("Remaining", remaining);
    }

    @Override public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(FINISHER, nbt.getBoolean("Finisher"));
        dataTracker.set(WARD, nbt.getBoolean("Ward"));
        if (nbt.contains("Remaining")) remaining = nbt.getInt("Remaining");
    }
}
