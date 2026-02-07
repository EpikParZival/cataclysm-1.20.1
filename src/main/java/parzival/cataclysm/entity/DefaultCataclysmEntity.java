package parzival.cataclysm.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import parzival.cataclysm.explosion.DefaultCataclysmExplosion;
import parzival.cataclysm.index.CataclysmBlocks;

public class DefaultCataclysmEntity extends CataclysmEntity {

    private int fuse = 120;

    public DefaultCataclysmEntity(EntityType<DefaultCataclysmEntity> entityType, World world) {
        super(entityType, world, CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState());

        // Default tier/power for this type (use this later for explosion radius if you want)
        setPower(4);

        // Usually you want these to NOT fall like a dumb rock
        this.setNoGravity(true);
    }

    @Override
    public void tick() {
        super.tick();

        if (this.getWorld().isClient) return;

        if (fuse > 0) {
            fuse--;
        } else {
            explode();
        }
    }

    public void explode() {
        if (this.getWorld().isClient) return;

        World world = this.getWorld();

        // ✅ Use the direction that the block set when it spawned this entity
        DefaultCataclysmExplosion.explode(world, this.getBlockPos(), getBlastDirection());

        // If you later add a tiered overload:
        // DefaultCataclysmExplosion.explode(world, this.getBlockPos(), getBlastDirection(), getPower());

        this.discard();
    }

    public void setFuse(int fuse) {
        this.fuse = fuse;
    }

    public int getFuse() {
        return fuse;
    }

    // --- NBT (persist fuse across saves/chunk unloads) ---

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("Fuse", fuse);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Fuse")) {
            fuse = nbt.getInt("Fuse");
        }
    }
}
