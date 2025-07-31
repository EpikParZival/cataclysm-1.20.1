package parzival.cataclysm.entity;

import ladysnake.blast.common.entity.StripminerEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import parzival.cataclysm.index.CataclysmBlocks;

public class CataclysmEntity extends StripminerEntity {
    private final BlockState blockState;
    private int power = 9;

    // Constructor used by FabricEntityTypeBuilder::create — must have exact EntityType<CataclysmEntity>
    public CataclysmEntity(EntityType<CataclysmEntity> type, World world) {
        super(type, world);
        this.blockState = CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState();
    }

    // Additional constructor with wildcard to allow more flexible usage
    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world, BlockState blockState) {
        super(type, world);
        this.blockState = blockState;
    }

    public int getPower() {
        return this.power;
    }

    public void setPower(int power) {
        this.power = power;
    }

    public BlockState getBlockState() {
        return blockState;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("Power", power);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        this.power = nbt.getInt("Power");
    }
}
