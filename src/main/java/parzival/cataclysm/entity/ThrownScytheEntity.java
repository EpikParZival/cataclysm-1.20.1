package parzival.cataclysm.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public class ThrownScytheEntity extends PersistentProjectileEntity {
    private ItemStack stack = ItemStack.EMPTY;
    private float spin;

    private boolean inGround = false;
    private float stuckYaw, stuckPitch, stuckRoll;
    private BlockPos stuckPos;
    private Direction stuckFace = Direction.UP;

    private boolean recalling = false;
    private int recallDelay = 0;

    private final List<LivingEntity> pinnedEntities = new ArrayList<>();

    private int returnHotbarSlot = -1;
    private float pinnedYawOffset = 0f, pinnedPitchOffset = 0f, pinnedRollOffset = 0f;

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, World world) {
        super(type, world);
        this.pickupType = PickupPermission.ALLOWED;
    }

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, LivingEntity owner, ItemStack stack, World world) {
        super(type, owner, world);
        this.stack = stack;
        this.pickupType = PickupPermission.ALLOWED;
        if (owner instanceof PlayerEntity p) this.returnHotbarSlot = p.getInventory().selectedSlot;
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        inGround = true;
        stuckPos = hit.getBlockPos();
        stuckFace = hit.getSide();

        Vec3d wallNormal = Vec3d.of(stuckFace.getVector()).normalize();
        Vec3d impact = hit.getPos().add(wallNormal.multiply(-0.05));
        setPos(impact.x, impact.y, impact.z);

        switch (stuckFace) {
            case UP -> stuckPitch = 90f;
            case DOWN -> stuckPitch = -90f;
            default -> stuckPitch = getPitch();
        }
        stuckYaw = getYaw();
        stuckRoll = 0f;

        freezeInPlace();
        recallDelay = 10;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        Entity target = hit.getEntity();
        Entity owner = getOwner();
        if (!(target instanceof LivingEntity livingTarget)) return;

        target.damage(getDamageSources().thrown(this, owner), 8.0f);

        if (!livingTarget.isAlive()) return;

        if (!attemptPin(livingTarget)) startRecall();
    }

    private void freezeInPlace() {
        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
        setNoGravity(true);
        setNoClip(true);
        setYaw(stuckYaw);
        setPitch(stuckPitch);
        prevYaw = stuckYaw;
        prevPitch = stuckPitch;
    }

    private void startRecall() {
        inGround = false;
        recalling = true;
        setNoClip(true);
        setNoGravity(true);
        recallDelay = 0;
        releasePinned();
        pickupType = PickupPermission.ALLOWED;
    }

    private boolean attemptPin(LivingEntity entity) {
        if (entity.squaredDistanceTo(getPos()) > 25) return false;

        Vec3d dir = getVelocity();
        if (dir.lengthSquared() < 1e-6) dir = new Vec3d(0, -1, 0);

        Vec3d horizontal = new Vec3d(dir.x, 0, dir.z);
        if (horizontal.lengthSquared() < 1e-4) return false;

        Vec3d stepDir = horizontal.normalize();
        Direction wallFace = directionToWallFace(stepDir).getOpposite();

        int baseY = (int) Math.floor(entity.getY());

        for (int i = 1; i <= 5; i++) {
            Vec3d checkPos = entity.getPos().add(stepDir.multiply(i));
            BlockPos blockPos = new BlockPos((int) Math.floor(checkPos.x), baseY, (int) Math.floor(checkPos.z));
            BlockPos above = blockPos.up();

            if (!getWorld().getBlockState(blockPos).isOpaque() || !getWorld().getBlockState(above).isOpaque())
                continue;

            BlockPos outsideLower = blockPos.offset(wallFace);
            BlockPos outsideUpper = above.offset(wallFace);
            if (getWorld().getBlockState(outsideLower).isOpaque() || getWorld().getBlockState(outsideUpper).isOpaque())
                continue;

            pinEntity(entity, blockPos, wallFace);
            return true;
        }
        return false;
    }

    private void pinEntity(LivingEntity entity, BlockPos wallPos, Direction wallFace) {
        if (pinnedEntities.contains(entity)) return;
        pinnedEntities.add(entity);

        Vec3d flushPos = flushPositionAgainstWall(entity, wallPos, wallFace);

        double heightOffset = -0.2;
        Vec3d entityPos = flushPos.add(0, heightOffset, 0);
        entity.refreshPositionAndAngles(entityPos.x, entityPos.y, entityPos.z, entity.getYaw(), entity.getPitch());

        Vec3d wallNormal = Vec3d.of(wallFace.getVector()).normalize();
        double scytheForward = 1.8;
        double scytheHeight = 1.2;
        Vec3d scythePos = entityPos.add(wallNormal.multiply(scytheForward)).add(0, scytheHeight, 0);
        setPos(scythePos.x, scythePos.y, scythePos.z);

        inGround = true;
        stuckPos = wallPos;
        stuckFace = wallFace;
        pickupType = PickupPermission.DISALLOWED;

        stuckYaw = switch (wallFace) {
            case NORTH -> 10f;
            case SOUTH -> 190f;
            case WEST  -> 95f;
            case EAST  -> -85f;
            default -> 0f;
        };
        stuckPitch = -5f;

        double dx = getX() - entity.getX();
        double dz = getZ() - entity.getZ();
        float yawRad = (float) Math.toRadians(entity.getYaw());
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double side = forwardX * dz - forwardZ * dx;
        stuckRoll = (side > 0 ? 42f : -42f);

        freezeInPlace();
    }

    private void releasePinned() {
        for (LivingEntity e : pinnedEntities) {
        }
        pinnedEntities.clear();
        pickupType = PickupPermission.ALLOWED;
    }

    private Vec3d flushPositionAgainstWall(LivingEntity entity, BlockPos wallPos, Direction wallFace) {
        double x = wallPos.getX() + 0.5;
        double y = entity.getY();
        double z = wallPos.getZ() + 0.5;

        double halfWidth = entity.getWidth() / 2.0;
        double inset = 0.01;

        switch (wallFace) {
            case NORTH -> z = wallPos.getZ() + 1.0 + inset + halfWidth;
            case SOUTH -> z = wallPos.getZ() - inset - halfWidth;
            case WEST  -> x = wallPos.getX() + 1.0 + inset + halfWidth;
            case EAST  -> x = wallPos.getX() - inset - halfWidth;
            default -> {}
        }
        return new Vec3d(x, y, z);
    }

    private Direction directionToWallFace(Vec3d dir) {
        double absX = Math.abs(dir.x), absZ = Math.abs(dir.z);
        if (absX >= absZ) return dir.x > 0 ? Direction.EAST : Direction.WEST;
        return dir.z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    @Override
    public void tick() {
        super.tick();

        if (getY() < -64) {
            startRecall();
            if (getY() < -128) startRecall();
            return;
        }

        if (stuckPos != null && inGround) {
            boolean stillValid;
            switch (stuckFace) {
                case NORTH, SOUTH, WEST, EAST -> {
                    boolean lowerOk = getWorld().getBlockState(stuckPos).isOpaque();
                    boolean upperOk = getWorld().getBlockState(stuckPos.up()).isOpaque();
                    stillValid = lowerOk && upperOk;
                }
                case UP, DOWN -> stillValid = getWorld().getBlockState(stuckPos).isOpaque();
                default -> stillValid = getWorld().getBlockState(stuckPos).isOpaque();
            }
            if (!stillValid) {
                releasePinned();
                startRecall();
            }
        }

        if (!pinnedEntities.isEmpty()) {
            freezeInPlace();

            for (LivingEntity e : pinnedEntities) {
                if (!e.isAlive()) continue;

                Vec3d wallNormal = Vec3d.of(stuckFace.getVector()).normalize();
                Vec3d pinPos = Vec3d.ofCenter(stuckPos.up())
                        .add(wallNormal.multiply(0.8))
                        .subtract(0, 1.5, 0);
                e.setVelocity(Vec3d.ZERO);
                e.setPos(pinPos.x, pinPos.y, pinPos.z);

                e.bodyYaw = stuckYaw;
                e.setSprinting(false);
                e.setSneaking(false);
                e.setSwimming(false);
                e.setPose(EntityPose.STANDING); // Use incapacitated Mixin Later

                float headYawDiff = e.getYaw() - stuckYaw;
                if (headYawDiff > 35f) e.setYaw(stuckYaw + 35f);
                else if (headYawDiff < -35f) e.setYaw(stuckYaw - 35f);

                float headPitchDiff = e.getPitch() - stuckPitch;
                if (headPitchDiff > 35f) e.setPitch(stuckPitch + 35f);
                else if (headPitchDiff < -35f) e.setPitch(stuckPitch - 35f);

            }
            return;
        }

        if (inGround && !recalling) {
            if (recallDelay-- <= 0) startRecall();
        }

        if (recalling) {
            if (recallDelay-- > 0) return;
            if (getOwner() instanceof PlayerEntity owner) {
                Vec3d toOwner = owner.getEyePos().subtract(getPos());
                setVelocity(toOwner.normalize().multiply(2.0));
                if (distanceTo(owner) < 1.5) {
                    if (!getWorld().isClient) {
                        boolean placed = false;
                        if (returnHotbarSlot >= 0 && owner.getInventory().getStack(returnHotbarSlot).isEmpty()) {
                            owner.getInventory().setStack(returnHotbarSlot, stack.copy());
                            placed = true;
                        }
                        if (!placed && !owner.getInventory().insertStack(stack.copy()))
                            owner.dropItem(stack.copy(), false);

                        releasePinned();
                        discard();
                        getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                                SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1f, 1f);
                    }
                    return;
                }
            }
        } else if (!inGround) spin = (spin + 40f) % 360f;
    }

    public boolean hasPinnedEntities() { return !pinnedEntities.isEmpty(); }

    public void setPinnedRotationOffsets(float yaw, float pitch, float roll) {
        this.pinnedYawOffset = yaw;
        this.pinnedPitchOffset = pitch;
        this.pinnedRollOffset = roll;
    }

    public float getSpin(float tickDelta) {
        return (inGround || recalling) ? 0f : (spin + (40f * tickDelta)) % 360f;
    }

    @Override
    protected ItemStack asItemStack() { return stack; }

    public boolean isInGround() { return inGround; }
    public float getStuckYaw() { return stuckYaw + pinnedYawOffset; }
    public float getStuckPitch() { return stuckPitch + pinnedPitchOffset; }
    public float getStuckRoll() { return stuckRoll + pinnedRollOffset; }
    public Direction getStuckFace() { return stuckFace; }
    public boolean isRecalling() { return recalling; }

    @Override
    public void writeCustomDataToNbt(NbtCompound tag) {
        super.writeCustomDataToNbt(tag);
        tag.put("Item", stack.writeNbt(new NbtCompound()));
        tag.putBoolean("InGround", inGround);
        tag.putBoolean("Recalling", recalling);
        tag.putInt("RecallDelay", recallDelay);
        tag.putFloat("StuckYaw", stuckYaw);
        tag.putFloat("StuckPitch", stuckPitch);
        tag.putFloat("StuckRoll", stuckRoll);
        tag.putInt("StuckFace", stuckFace.getId());
        tag.putInt("ReturnSlot", returnHotbarSlot);
        tag.putFloat("PinnedYawOffset", pinnedYawOffset);
        tag.putFloat("PinnedPitchOffset", pinnedPitchOffset);
        tag.putFloat("PinnedRollOffset", pinnedRollOffset);
        if (stuckPos != null) tag.putLong("StuckPos", stuckPos.asLong());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound tag) {
        super.readCustomDataFromNbt(tag);
        stack = ItemStack.fromNbt(tag.getCompound("Item"));
        inGround = tag.getBoolean("InGround");
        recalling = tag.getBoolean("Recalling");
        recallDelay = tag.getInt("RecallDelay");
        stuckYaw = tag.getFloat("StuckYaw");
        stuckPitch = tag.getFloat("StuckPitch");
        stuckRoll = tag.getFloat("StuckRoll");
        stuckFace = Direction.byId(tag.getInt("StuckFace"));
        returnHotbarSlot = tag.contains("ReturnSlot") ? tag.getInt("ReturnSlot") : -1;
        pinnedYawOffset = tag.contains("PinnedYawOffset") ? tag.getFloat("PinnedYawOffset") : 0f;
        pinnedPitchOffset = tag.contains("PinnedPitchOffset") ? tag.getFloat("PinnedPitchOffset") : 0f;
        pinnedRollOffset = tag.contains("PinnedRollOffset") ? tag.getFloat("PinnedRollOffset") : 0f;
        if (tag.contains("StuckPos")) stuckPos = BlockPos.fromLong(tag.getLong("StuckPos"));
    }

    @Override
    public boolean doesRenderOnFire() { return false; }

    @Override
    public void onPlayerCollision(PlayerEntity player) {
        if (hasPinnedEntities()) return;
        super.onPlayerCollision(player);
    }
}
