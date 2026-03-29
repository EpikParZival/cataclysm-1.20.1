package parzival.cataclysm.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;

public class BloodsparkRodItem extends Item {

    private static final String CHARGE_KEY = "BloodsparkCharge";
    private static final String LOCKED_TARGET_KEY = "BloodsparkLockedTarget";
    private static final String LOCKED_YAW_KEY = "BloodsparkLockedYaw";
    private static final String LOCKED_PITCH_KEY = "BloodsparkLockedPitch";

    private static final int MAX_CHARGE = 160;
    private static final int CHARGE_DRAIN_PER_TICK = 2;
    private static final int CHARGE_REGEN_PER_TICK = 1;
    private static final int MIN_USE_CHARGE = 2;

    private static final int MAX_USE_TIME = 72000;
    private static final double MAX_RANGE = 12.0D;

    // Small damage, but every tick.
    private static final float DAMAGE_PER_TICK = 0.18F;

    public BloodsparkRodItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);

        if (getCharge(stack) < MIN_USE_CHARGE) {
            return TypedActionResult.fail(stack);
        }

        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }

        int charge = getCharge(stack);
        if (charge <= 0) {
            clearLockedTarget(stack);
            player.stopUsingItem();
            return;
        }

        LivingEntity target = findTarget(world, player, 1.0F);

        if (target != null) {
            updateLockedTarget(stack, target);
            lockTargetInPlace(stack, target);

            if (!world.isClient) {
                applyElectrocutionDamage(player, target);

                if (player.age % 3 == 0) {
                    world.playSound(
                            null,
                            target.getX(),
                            target.getY(),
                            target.getZ(),
                            SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT,
                            player.getSoundCategory(),
                            0.18F,
                            1.8F + (world.random.nextFloat() * 0.15F)
                    );
                }
            }
        } else {
            clearLockedTarget(stack);
        }

        charge -= CHARGE_DRAIN_PER_TICK;
        if (charge <= 0) {
            setCharge(stack, 0);
            clearLockedTarget(stack);

            if (!world.isClient) {
                world.playSound(
                        null,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT,
                        player.getSoundCategory(),
                        1.0F,
                        0.7F
                );
            }

            player.stopUsingItem();
            return;
        }

        setCharge(stack, charge);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        clearLockedTarget(stack);
        super.onStoppedUsing(stack, world, user, remainingUseTicks);
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, world, entity, slot, selected);

        if (!(entity instanceof PlayerEntity player)) {
            return;
        }

        boolean activelyUsingThis = player.isUsingItem() && player.getActiveItem() == stack;

        if (!activelyUsingThis) {
            int charge = getCharge(stack);
            if (charge < MAX_CHARGE) {
                setCharge(stack, charge + CHARGE_REGEN_PER_TICK);
            }
            clearLockedTarget(stack);
        }
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return MAX_USE_TIME;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public boolean isItemBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getItemBarStep(ItemStack stack) {
        return Math.round((13.0F * getCharge(stack)) / MAX_CHARGE);
    }

    @Override
    public int getItemBarColor(ItemStack stack) {
        return 0xB80F18;
    }

    public static int getCharge(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(CHARGE_KEY)) {
            return MAX_CHARGE;
        }
        return MathHelper.clamp(nbt.getInt(CHARGE_KEY), 0, MAX_CHARGE);
    }

    private static void setCharge(ItemStack stack, int charge) {
        stack.getOrCreateNbt().putInt(CHARGE_KEY, MathHelper.clamp(charge, 0, MAX_CHARGE));
    }

    private static void updateLockedTarget(ItemStack stack, LivingEntity target) {
        NbtCompound nbt = stack.getOrCreateNbt();

        UUID currentTargetId = nbt.containsUuid(LOCKED_TARGET_KEY) ? nbt.getUuid(LOCKED_TARGET_KEY) : null;
        if (currentTargetId == null || !currentTargetId.equals(target.getUuid())) {
            nbt.putUuid(LOCKED_TARGET_KEY, target.getUuid());
            nbt.putFloat(LOCKED_YAW_KEY, target.getYaw());
            nbt.putFloat(LOCKED_PITCH_KEY, target.getPitch());
        }
    }

    private static void clearLockedTarget(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return;
        }

        nbt.remove(LOCKED_TARGET_KEY);
        nbt.remove(LOCKED_YAW_KEY);
        nbt.remove(LOCKED_PITCH_KEY);

        if (nbt.isEmpty()) {
            stack.setNbt(null);
        }
    }

    private static void lockTargetInPlace(ItemStack stack, LivingEntity target) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.containsUuid(LOCKED_TARGET_KEY)) {
            return;
        }

        float lockedYaw = nbt.getFloat(LOCKED_YAW_KEY);
        float lockedPitch = nbt.getFloat(LOCKED_PITCH_KEY);

        target.setVelocity(Vec3d.ZERO);
        target.velocityModified = true;
        target.fallDistance = 0.0F;

        target.setYaw(lockedYaw);
        target.setPitch(lockedPitch);
        target.prevYaw = lockedYaw;
        target.prevPitch = lockedPitch;

        target.setHeadYaw(lockedYaw);
        target.prevHeadYaw = lockedYaw;
        target.bodyYaw = lockedYaw;
        target.prevBodyYaw = lockedYaw;

        if (target instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.networkHandler.requestTeleport(
                    serverPlayer.getX(),
                    serverPlayer.getY(),
                    serverPlayer.getZ(),
                    lockedYaw,
                    lockedPitch
            );
        }
    }

    private static void applyElectrocutionDamage(PlayerEntity attacker, LivingEntity target) {
        float damage = DAMAGE_PER_TICK;

        if (target.isTouchingWaterOrRain()) {
            damage += 0.08F;
        }

        // This is the likely dedicated-server difference:
        // vanilla hurt / regen frames make repeated hits feel slow as hell.
        target.timeUntilRegen = 0;
        target.hurtTime = 0;
        target.maxHurtTime = 0;

        boolean hit = target.damage(attacker.getDamageSources().magic(), damage);

        // Force the hurt window back down again so next tick can hit too.
        target.timeUntilRegen = 0;
        target.hurtTime = 0;
        target.maxHurtTime = 0;

        if (!hit && target.isAlive()) {
            float newHealth = target.getHealth() - damage;

            if (newHealth <= 0.0F) {
                target.setHealth(0.0F);
                target.onDeath(attacker.getDamageSources().magic());
            } else {
                target.setHealth(newHealth);
            }
        }
    }

    public static LivingEntity findTarget(World world, PlayerEntity user, float tickDelta) {
        Vec3d start = user.getCameraPosVec(tickDelta);
        Vec3d look = user.getRotationVec(tickDelta);
        Vec3d maxEnd = start.add(look.multiply(MAX_RANGE));

        BlockHitResult blockHit = world.raycast(new RaycastContext(
                start,
                maxEnd,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                user
        ));

        Vec3d end = blockHit.getType() == HitResult.Type.MISS ? maxEnd : blockHit.getPos();

        Box searchBox = user.getBoundingBox()
                .stretch(look.multiply(MAX_RANGE))
                .expand(1.5D);

        LivingEntity bestTarget = null;
        double bestDistanceSq = Double.MAX_VALUE;

        for (Entity entity : world.getOtherEntities(user, searchBox, e ->
                e instanceof LivingEntity living &&
                        living.isAlive() &&
                        !living.isSpectator())) {

            Box box = entity.getBoundingBox().expand(0.35D);
            Optional<Vec3d> hit = box.raycast(start, end);

            if (hit.isPresent()) {
                double distanceSq = start.squaredDistanceTo(hit.get());
                if (distanceSq < bestDistanceSq) {
                    bestDistanceSq = distanceSq;
                    bestTarget = (LivingEntity) entity;
                }
            }
        }

        return bestTarget;
    }

    public static Vec3d getBeamStart(PlayerEntity user, float tickDelta) {
        Vec3d camera = user.getCameraPosVec(tickDelta);
        Vec3d look = user.getRotationVec(tickDelta);
        return camera.add(look.multiply(0.55D));
    }

    public static Vec3d getBeamEnd(LivingEntity target, float tickDelta) {
        double x = MathHelper.lerp(tickDelta, target.prevX, target.getX());
        double y = MathHelper.lerp(tickDelta, target.prevY, target.getY()) + (target.getHeight() * 0.55D);
        double z = MathHelper.lerp(tickDelta, target.prevZ, target.getZ());
        return new Vec3d(x, y, z);
    }
}