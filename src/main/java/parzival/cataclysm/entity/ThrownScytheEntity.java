package parzival.cataclysm.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class ThrownScytheEntity extends PersistentProjectileEntity {
    private ItemStack stack = ItemStack.EMPTY;

    // Airborne spin state
    private float spin;

    // Stuck state
    private boolean inGround = false;
    private float stuckYaw;
    private float stuckPitch;
    private float stuckRoll;
    private BlockPos stuckPos;
    private Direction stuckFace = Direction.UP;

    // Recall / loyalty-like
    private boolean recalling = false;
    private int recallDelay = 0;

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, World world) {
        super(type, world);
    }

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, LivingEntity owner, ItemStack stack, World world) {
        super(type, owner, world);
        this.stack = stack;
    }

    // --- Hits ---------------------------------------------------------------
    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);

        this.inGround = true;
        this.stuckPos = hit.getBlockPos();
        this.stuckFace = hit.getSide();

        // Position exactly at hit
        Vec3d impact = hit.getPos();
        this.setPos(impact.x, impact.y, impact.z);

        // Orientation
        if (stuckFace == Direction.UP) {
            this.stuckYaw = this.getYaw();
            this.stuckPitch = 90f;
            this.stuckRoll = 0f;
        } else if (stuckFace == Direction.DOWN) {
            this.stuckYaw = this.getYaw();
            this.stuckPitch = -90f;
            this.stuckRoll = 0f;
        } else {
            this.stuckYaw = this.getYaw();
            this.stuckPitch = this.getPitch();
            this.stuckRoll = 0f;
        }

        freezeInPlace();
        recallDelay = 20; // ~1s delay before recall
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);

        hit.getEntity().damage(getDamageSources().thrown(this, this.getOwner()), 8.0f);

        // Instantly recall on entity hit
        startRecall(0);
    }

    private void freezeInPlace() {
        this.setVelocity(Vec3d.ZERO);
        this.velocityDirty = true;
        this.setNoGravity(true);
        this.setNoClip(true);

        this.setYaw(this.stuckYaw);
        this.setPitch(this.stuckPitch);
        this.prevYaw = this.stuckYaw;
        this.prevPitch = this.stuckPitch;
    }

    private void startRecall(int delay) {
        this.inGround = false;
        this.recalling = true;
        this.noClip = true;
        this.setNoGravity(true);
        this.recallDelay = delay;
    }

    // --- Tick ---------------------------------------------------------------
    @Override
    public void tick() {
        super.tick();

        if (recalling) {
            if (recallDelay > 0) {
                recallDelay--;
            } else {
                // Fly back toward owner
                if (getOwner() instanceof PlayerEntity owner) {
                    Vec3d toOwner = owner.getEyePos().subtract(this.getPos()).normalize().multiply(1.5);
                    this.setVelocity(toOwner);

                    // Check arrival
                    if (this.distanceTo(owner) < 1.5) {
                        owner.getInventory().insertStack(stack.copy());
                        this.discard();
                        return;
                    }

                    // Spin during recall
                    spin += 50f;
                    if (spin >= 360f) spin -= 360f;
                }
            }
        } else if (!inGround) {
            // In-flight spin
            spin += 40f;
            if (spin >= 360f) spin -= 360f;
        } else {
            if (!this.getVelocity().equals(Vec3d.ZERO)) {
                this.setVelocity(Vec3d.ZERO);
                this.velocityDirty = true;
            }
        }
    }

    public boolean collides() {
        return !inGround && !recalling;
    }

    // --- Rendering helpers & item ------------------------------------------
    @Override
    protected ItemStack asItemStack() {
        return this.stack;
    }

    public float getSpin(float tickDelta) {
        return (inGround && !recalling) ? 0f : (spin + (40f * tickDelta)) % 360f;
    }

    public boolean isInGround() { return inGround; }
    public float getStuckYaw()   { return stuckYaw; }
    public float getStuckPitch() { return stuckPitch; }
    public float getStuckRoll()  { return stuckRoll; }
    public Direction getStuckFace() { return stuckFace; }
    public boolean isRecalling() { return recalling; }

    // --- NBT ---------------------------------------------------------------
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
        if (tag.contains("StuckPos")) stuckPos = BlockPos.fromLong(tag.getLong("StuckPos"));
    }

    @Override
    public boolean doesRenderOnFire() {
        return false;
    }
}
