package parzival.cataclysm.mixin.character.type.illager;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.JumpingMount;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.RavagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.entity.EntityStatuses;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import parzival.cataclysm.character.type.illager.ability.RavagerMountControl;
import parzival.cataclysm.character.type.illager.ability.RavagerRiding;

@Mixin(RavagerEntity.class)
public abstract class RavagerMountMixin extends RaiderEntity implements JumpingMount, RavagerMountControl {
    @Shadow public int attackTick;
    @Shadow private int stunTick;
    @Shadow private int roarTick;
    @Unique private static final net.minecraft.entity.data.TrackedData<Boolean> CATACLYSM_CHARGING =
            net.minecraft.entity.data.DataTracker.registerData(RavagerEntity.class, net.minecraft.entity.data.TrackedDataHandlerRegistry.BOOLEAN);
    @Unique private int cataclysm$chargeTicks;
    @Unique private int cataclysm$chargeCooldown;
    @Unique private float cataclysm$chargeYaw;
    @Unique private int cataclysm$biteCooldown;
    @Unique private int cataclysm$roarCooldown;
    @Unique private boolean cataclysm$commandedRoar;
    @Unique private float cataclysm$jumpStrength;

    protected RavagerMountMixin(EntityType<? extends RaiderEntity> type, World world) {
        super(type, world);
    }

    @Inject(method = "getControllingPassenger", at = @At("HEAD"), cancellable = true)
    private void cataclysm$checkPlayerRider(CallbackInfoReturnable<LivingEntity> cir) {
        if (cataclysm$isCharging() || getFirstPassenger() instanceof PlayerEntity player && !RavagerRiding.isOwnerWithBook(player)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void cataclysm$tickMount(CallbackInfo ci) {
        if (!getWorld().isClient) {
            if (cataclysm$chargeCooldown > 0) cataclysm$chargeCooldown--;
            if (cataclysm$isCharging()) {
                if (!isAlive() || RavagerRiding.getRider((RavagerEntity)(Object)this) == null || ++cataclysm$chargeTicks > 64) {
                    cataclysm$stopCharge();
                } else if (cataclysm$chargeTicks == 21) {
                    cataclysm$animateRoar();
                    playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1.0F, 1.0F);
                    RavagerRiding.broadcastRoarAnimation((RavagerEntity)(Object)this);
                }
            }
        }
        if (cataclysm$biteCooldown > 0) cataclysm$biteCooldown--;
        if (cataclysm$roarCooldown > 0) cataclysm$roarCooldown--;
        if (roarTick == 0) cataclysm$commandedRoar = false;
        if (RavagerRiding.getRider((RavagerEntity) (Object) this) == null) cataclysm$jumpStrength = 0.0F;
        if (getFirstPassenger() instanceof PlayerEntity player && !RavagerRiding.isOwnerWithBook(player)) {
            cataclysm$jumpStrength = 0.0F;
            if (!getWorld().isClient) player.stopRiding();
        }
    }

    @Override
    protected void tickControlled(PlayerEntity player, Vec3d movementInput) {
        setYaw(player.getYaw());
        setPitch(player.getPitch() * 0.5F);
        prevYaw = bodyYaw = headYaw = getYaw();
        if (isLogicalSideForUpdatingMovement() && isOnGround()) {
            if (cataclysm$jumpStrength > 0.0F && canJump()) {
                Vec3d velocity = getVelocity();
                double vertical = 0.7 * cataclysm$jumpStrength * getJumpVelocityMultiplier()
                        + getJumpBoostVelocityModifier();
                setVelocity(velocity.x, vertical, velocity.z);
                if (movementInput.z > 0.0) {
                    float yaw = getYaw() * MathHelper.RADIANS_PER_DEGREE;
                    setVelocity(getVelocity().add(-0.4F * MathHelper.sin(yaw) * cataclysm$jumpStrength,
                            0.0, 0.4F * MathHelper.cos(yaw) * cataclysm$jumpStrength));
                }
                velocityDirty = true;
            }
            cataclysm$jumpStrength = 0.0F;
        }
    }

    @Override
    protected Vec3d getControlledMovementInput(PlayerEntity player, Vec3d movementInput) {
        if (!RavagerRiding.isOwnerWithBook(player) || attackTick > 0 || stunTick > 0 || roarTick > 0) {
            return Vec3d.ZERO;
        }
        float forward = player.forwardSpeed;
        if (forward <= 0.0F) forward *= 0.25F;
        return new Vec3d(player.sidewaysSpeed * 0.5F, 0.0, forward);
    }

    @Override
    protected float getSaddledSpeed(PlayerEntity player) {
        return (float) getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED);
    }

    @Override
    public void setJumpStrength(int strength) {
        if (!canJump()) return;
        int clamped = MathHelper.clamp(strength, 0, 90);
        cataclysm$jumpStrength = clamped == 90 ? 1.0F : 0.4F + 0.4F * clamped / 90.0F;
    }

    @Override
    public boolean canJump() {
        return RavagerRiding.getRider((RavagerEntity) (Object) this) != null
                && !cataclysm$isCharging() && attackTick == 0 && stunTick == 0 && roarTick == 0;
    }

    @Override
    public void startJumping(int height) {
        setJumpStrength(height);
    }

    @Override
    public void stopJumping() {}

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(CATACLYSM_CHARGING, false);
    }

    @Override
    public boolean cataclysm$isCharging() { return dataTracker.get(CATACLYSM_CHARGING); }

    @Override
    public boolean cataclysm$beginCharge() {
        if (getWorld().isClient || cataclysm$chargeCooldown > 0 || !canJump() || !isOnGround()) return false;
        cataclysm$chargeYaw = RavagerRiding.getRider((RavagerEntity)(Object)this).getYaw();
        cataclysm$chargeTicks = 0;
        cataclysm$chargeCooldown = 200;
        cataclysm$jumpStrength = 0;
        setVelocity(Vec3d.ZERO);
        dataTracker.set(CATACLYSM_CHARGING, true);
        return true;
    }

    @Unique
    private void cataclysm$stopCharge() {
        dataTracker.set(CATACLYSM_CHARGING, false);
        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
    }

    @Override
    public void travel(Vec3d movementInput) {
        if (!cataclysm$isCharging()) { super.travel(movementInput); return; }
        // With no controlling passenger during charge, the server owns movement and
        // vanilla rejects client vehicle-move packets. Tracked state also disables prediction.
        if (getWorld().isClient) return;
        setYaw(cataclysm$chargeYaw);
        prevYaw = bodyYaw = headYaw = cataclysm$chargeYaw;
        boolean rushing = cataclysm$chargeTicks > 40;
        double speed = cataclysm$chargeTicks <= 20 ? -0.13 : rushing ? 0.95 : 0;
        Vec3d direction = Vec3d.fromPolar(0, cataclysm$chargeYaw);
        if (!parzival.cataclysm.character.type.illager.ability.RavagerCharge.move(
                (RavagerEntity)(Object)this, direction, speed, rushing) && rushing) cataclysm$stopCharge();
    }

    @Override
    public boolean cataclysm$bite(@Nullable LivingEntity target) {
        if (getWorld().isClient || cataclysm$biteCooldown > 0 || !canJump()) return false;
        cataclysm$biteCooldown = 20;
        if (target != null) {
            ((RavagerEntity) (Object) this).tryAttack(target);
        } else {
            attackTick = 10;
            getWorld().sendEntityStatus(this, EntityStatuses.PLAY_ATTACK_SOUND);
            playSound(SoundEvents.ENTITY_RAVAGER_ATTACK, 1.0F, 1.0F);
        }
        return true;
    }

    @Override
    public boolean cataclysm$beginRoar() {
        if (getWorld().isClient || cataclysm$roarCooldown > 0 || !canJump()) return false;
        cataclysm$roarCooldown = 40;
        cataclysm$animateRoar();
        return true;
    }

    @Override
    public void cataclysm$animateRoar() {
        roarTick = 20;
        cataclysm$commandedRoar = true;
    }

    @Inject(method = "roar", at = @At("HEAD"), cancellable = true)
    private void cataclysm$replaceCommandedRoarDamage(CallbackInfo ci) {
        // The commanded roar already applies damage and knockback once, along with slowness.
        // Prevent a second vanilla hit even if the rider dismounts during the animation.
        if (cataclysm$commandedRoar) ci.cancel();
    }
}
