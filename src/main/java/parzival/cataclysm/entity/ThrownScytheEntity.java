package parzival.cataclysm.entity;

import dev.doctor4t.arsenal.Arsenal;
import dev.doctor4t.arsenal.cca.ArsenalComponents;
import dev.doctor4t.arsenal.cca.BackWeaponComponent;
import dev.doctor4t.arsenal.index.ArsenalTags;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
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
    private int recallTicks = 0; // For auto-recall after 5 seconds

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

        stuckYaw = getYaw();
        stuckPitch = switch (stuckFace) {
            case UP -> 90f;
            case DOWN -> -90f;
            default -> getPitch();
        };
        stuckRoll = 0f;

        freezeInPlace();
        recallDelay = 10;
        recallTicks = 0;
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
        if (inGround && !recalling) {
            setVelocity(Vec3d.ZERO);
            velocityDirty = true;
            setNoGravity(true);
            setNoClip(true);
            prevYaw = stuckYaw;
            prevPitch = stuckPitch;
            setYaw(stuckYaw);
            setPitch(stuckPitch);
        }
    }

    public void startRecall() {
        if (recalling) return;

        recalling = true;

        releasePinned();

        inGround = false;
        setNoClip(true);
        setNoGravity(true);
        pickupType = PickupPermission.ALLOWED;
        setVelocity(Vec3d.ZERO);
        velocityDirty = true;
        recallTicks = 0;

        BlockPos pos = new BlockPos((int) getX(), (int) getY(), (int) getZ());
        while (!getWorld().getBlockState(pos).isAir() && pos.getY() < getWorld().getTopY()) {
            setPos(getX(), getY() + 1.0, getZ());
            pos = new BlockPos((int) getX(), (int) getY(), (int) getZ());
        }
    }


    private boolean attemptPin(LivingEntity entity) {
        if (entity.squaredDistanceTo(getPos()) > 25) return false;

        Vec3d dir = getVelocity();
        if (dir.lengthSquared() < 1e-6) dir = new Vec3d(0, -1, 0);

        Vec3d horizontal = new Vec3d(dir.x, 0, dir.z);
        if (horizontal.lengthSquared() < 1e-4) return false;

        Vec3d stepDir = horizontal.normalize();
        Direction wallFace = directionToWallFace(stepDir).getOpposite();

        double entityBottomY = entity.getY();

        for (int i = 1; i <= 7; i++) {
            Vec3d checkPos = entity.getPos().add(stepDir.multiply(i));
            BlockPos wallBase = new BlockPos((int) Math.floor(checkPos.x), (int) Math.floor(entityBottomY), (int) Math.floor(checkPos.z));

            boolean wallCoversEntity = true;
            for (int y = 0; y < Math.ceil(entity.getHeight()); y++) {
                if (!getWorld().getBlockState(wallBase.up(y)).isOpaque()) {
                    wallCoversEntity = false;
                    break;
                }
            }
            if (!wallCoversEntity) continue;

            BlockPos outsideLower = wallBase.offset(wallFace);
            BlockPos outsideUpper = wallBase.up((int) Math.ceil(entity.getHeight()) - 1).offset(wallFace);
            if (getWorld().getBlockState(outsideLower).isOpaque() || getWorld().getBlockState(outsideUpper).isOpaque())
                continue;

            pinEntity(entity, wallBase, wallFace);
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
        Vec3d scythePos = entityPos.add(wallNormal.multiply(1.8)).add(0, 1.2, 0);
        setPos(scythePos.x, scythePos.y, scythePos.z);

        inGround = true;
        stuckPos = wallPos;
        stuckFace = wallFace;
        pickupType = PickupPermission.DISALLOWED;

        stuckYaw = switch (wallFace) {
            case NORTH -> 10f;
            case SOUTH -> 190f;
            case WEST -> 95f;
            case EAST -> -85f;
            default -> 0f;
        };
        stuckPitch = -5f;

        double dx = getX() - entity.getX();
        double dz = getZ() - entity.getZ();
        float yawRad = (float) Math.toRadians(entity.getYaw());
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double side = forwardX * dz - forwardZ * dx;
        stuckRoll = (side > 0 ? -42f : 42f);

        freezeInPlace();
    }

    public void releasePinned() {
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
            case WEST -> x = wallPos.getX() + 1.0 + inset + halfWidth;
            case EAST -> x = wallPos.getX() - inset - halfWidth;
            default -> {}
        }
        return new Vec3d(x, y, z);
    }

    private Direction directionToWallFace(Vec3d dir) {
        double absX = Math.abs(dir.x), absZ = Math.abs(dir.z);
        if (absX >= absZ) return dir.x > 0 ? Direction.EAST : Direction.WEST;
        return dir.z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private void checkPinnedBlock() {
        if (!inGround || stuckPos == null || pinnedEntities.isEmpty()) return;

        // 🔹 Require the block ABOVE stuckPos to remain solid
        BlockPos upperBlock = stuckPos.up();
        if (!getWorld().getBlockState(upperBlock).isOpaque()) {
            releasePinned();
            startRecall();
        }
    }


 /*   public void setReturnSlotFromOwner() {
        if (!(getOwner() instanceof PlayerEntity player)) return;

        // Check hotbar
        for (int i = 0; i < player.getInventory().main.size(); i++) {
            if (player.getInventory().getStack(i) == stack) {
                returnHotbarSlot = i;
                return;
            }
        }

        // Check offhand
        if (player.getOffHandStack() == stack) {
            returnHotbarSlot = -2; // Use -2 for offhand
            return;
        }

        // Check Arsenal backslot
        BackWeaponComponent backComp = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
        if (backComp != null && backComp.getBackWeapon().isStackable()) {
            returnHotbarSlot = -3; // Use -3 for backslot
        }
    }

    public void returnToOwnerSlot() {
        if (!(getOwner() instanceof PlayerEntity player)) return;

        boolean placed = false;
        if (returnHotbarSlot >= 0 && player.getInventory().getStack(returnHotbarSlot).isEmpty()) {
            player.getInventory().setStack(returnHotbarSlot, stack.copy());
            placed = true;
        } else if (returnHotbarSlot == -2 && player.getOffHandStack().isEmpty()) {
            player.setStackInHand(Hand.OFF_HAND, stack.copy());
            placed = true;
        } else if (returnHotbarSlot == -3) {
            BackWeaponComponent backComp = ArsenalComponents.BACK_WEAPON_COMPONENT.get(player);
            if (backComp != null) {
                backComp.setHoldingBackWeapon();
                placed = true;
            }
        }

        if (!placed) player.dropItem(stack.copy(), false);

        discard();
    } */



    @Override
    public void tick() {
        super.tick();
        // ✅ Release pinned entities if the wall block is gone
        checkPinnedBlock();
        // Remove dead entities from pinned list
        pinnedEntities.removeIf(e -> !e.isAlive());

        // 🔹 Recalling logic has highest priority
        if (recalling) {
            recallTicks++;

            if (getOwner() instanceof PlayerEntity owner) {
                Vec3d toOwner = owner.getEyePos().subtract(getPos());
                double distance = toOwner.length();

                if (distance > 0.1) {
                    Vec3d recallVec = toOwner.normalize().multiply(Math.min(2.0, distance));
                    setVelocity(recallVec);
                }

                // Pick up scythe when close enough
                if (distance < 1.5 && !getWorld().isClient) {
                    boolean placed = false;
                    if (returnHotbarSlot >= 0 && owner.getInventory().getStack(returnHotbarSlot).isEmpty()) {
                        owner.getInventory().setStack(returnHotbarSlot, stack.copy());
                        placed = true;
                    }

                    if (!placed && !owner.getInventory().insertStack(stack.copy())) {
                        owner.dropItem(stack.copy(), false);
                    }

                    discard();
                    getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                            SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1f, 1f);
                    return;
                }
            }
            return;
        }


        // 🔹 Handle pinned entities
        if (!pinnedEntities.isEmpty()) {
            freezeInPlace();

            for (LivingEntity e : pinnedEntities) {
                if (!e.isAlive()) continue;

                // Keep entity flush against wall, not inside it
                Vec3d wallNormal = Vec3d.of(stuckFace.getVector()).normalize();
                Vec3d pinPos = Vec3d.ofCenter(stuckPos.up())
                        .add(wallNormal.multiply(0.8))
                        .subtract(0, 1.5, 0);

                e.setVelocity(Vec3d.ZERO);
                e.setPos(pinPos.x, pinPos.y, pinPos.z);

                // Keep entity facing correct way
                e.bodyYaw = (stuckFace == Direction.NORTH || stuckFace == Direction.SOUTH)
                        ? (stuckYaw + 180f) % 360f
                        : stuckYaw;

                e.setSprinting(false);
                e.setSneaking(false);
                e.setSwimming(false);
                e.setJumping(false);

                // Lock head yaw/pitch within ±35°
                float headYawDiff = e.getYaw() - stuckYaw;
                if (headYawDiff > 35f) e.setYaw(stuckYaw + 35f);
                else if (headYawDiff < -35f) e.setYaw(stuckYaw - 35f);

                float headPitchDiff = e.getPitch() - stuckPitch;
                if (headPitchDiff > 35f) e.setPitch(stuckPitch + 35f);
                else if (headPitchDiff < -35f) e.setPitch(stuckPitch - 35f);
            }
            return;
        }

        // 🔹 In-ground logic (when not recalling or pinning)
        if (inGround) {
            if (recallDelay-- <= 0) startRecall();
            return;
        }

        // 🔹 Spin while flying
        spin = (spin + 40f) % 360f;

        // 🔹 Auto recall after 5 seconds (100 ticks) in flight
        if (recallTicks++ > 100) startRecall();
    }

    public boolean isPlayerPinned(PlayerEntity player) { return pinnedEntities.contains(player); }
    public boolean hasPinnedEntities() { return !pinnedEntities.isEmpty(); }

    public void setPinnedRotationOffsets(float yaw, float pitch, float roll) {
        this.pinnedYawOffset = yaw;
        this.pinnedPitchOffset = pitch;
        this.pinnedRollOffset = roll;
    }

    public float getSpin(float tickDelta) { return (inGround || recalling) ? 0f : (spin + (40f * tickDelta)) % 360f; }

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
