package parzival.cataclysm.entity;

import ladysnake.blast.common.entity.StripminerEntity;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import parzival.cataclysm.index.CataclysmBlocks;

public class CataclysmEntity extends StripminerEntity {
    private final BlockState blockState;
    private int power = 9;



    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world, BlockState defaultState) {
        super(type, world);
        this.blockState = CataclysmBlocks.DEFAULT_CATACLYSM_BLOCK.getDefaultState();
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
