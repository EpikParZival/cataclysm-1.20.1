package parzival.cataclysm.entity;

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

public class ThrownScytheEntity extends PersistentProjectileEntity {
    private ItemStack stack = ItemStack.EMPTY;

    private float spin;

    private boolean inGround = false;
    private float stuckYaw;
    private float stuckPitch;
    private float stuckRoll;
    private BlockPos stuckPos;
    private Direction stuckFace = Direction.UP;

    private boolean recalling = false;
    private int recallDelay = 0;

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, World world) {
        super(type, world);
    }

    public ThrownScytheEntity(EntityType<? extends ThrownScytheEntity> type, LivingEntity owner, ItemStack stack, World world) {
        super(type, owner, world);
        this.stack = stack;
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);

        this.inGround = true;
        this.stuckPos = hit.getBlockPos();
        this.stuckFace = hit.getSide();

        Vec3d impact = hit.getPos();
        this.setPos(impact.x, impact.y, impact.z);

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
        recallDelay = 20;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        hit.getEntity().damage(getDamageSources().thrown(this, this.getOwner()), 8.0f);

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

    @Override
    public void tick() {
        super.tick();

        if (recalling) {
            if (recallDelay > 10) {
                recallDelay--;
            } else if (getOwner() instanceof PlayerEntity owner) {
                Vec3d toOwner = owner.getEyePos().subtract(this.getPos());
                double speed = 2.0; // max loyalty speed
                this.setVelocity(toOwner.normalize().multiply(speed));

                if (this.distanceTo(owner) < 1.5) {
                    if (!owner.getInventory().insertStack(stack.copy())) {
                        owner.dropItem(stack.copy(), false);
                    }
                    this.discard();
                    getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                            SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1.0F, 1.0F);
                    return;
                }
            }
        } else if (!inGround) {
            spin += 40f;
            if (spin >= 360f) spin -= 360f;
        } else {
            if (age > 40) {
                startRecall(0);
            }
            if (!this.getVelocity().equals(Vec3d.ZERO)) {
                this.setVelocity(Vec3d.ZERO);
                this.velocityDirty = true;
            }
        }
    }

    public boolean collides() {
        return !inGround && !recalling;
    }

    @Override
    protected ItemStack asItemStack() {
        return this.stack;
    }

    public float getSpin(float tickDelta) {
        return (inGround || recalling) ? 0f : (spin + (40f * tickDelta)) % 360f;
    }

    public boolean isInGround() { return inGround; }
    public float getStuckYaw()   { return stuckYaw; }
    public float getStuckPitch() { return stuckPitch; }
    public float getStuckRoll()  { return stuckRoll; }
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
