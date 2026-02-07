package parzival.cataclysm.entity;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.Optional;

public class CataclysmEntity extends Entity {

    private static final TrackedData<Optional<BlockState>> DISPLAY_STATE =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.OPTIONAL_BLOCK_STATE);

    private static final TrackedData<Integer> POWER =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private static final TrackedData<Integer> BLAST_DIR =
            DataTracker.registerData(CataclysmEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world, BlockState defaultState) {
        super(type, world);
        setDisplayBlockState(defaultState);
        setPower(9);
        setBlastDirection(Direction.UP);
    }

    public CataclysmEntity(EntityType<? extends CataclysmEntity> type, World world) {
        this(type, world, Blocks.AIR.getDefaultState());
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(DISPLAY_STATE, Optional.of(Blocks.AIR.getDefaultState()));
        this.dataTracker.startTracking(POWER, 9);
        this.dataTracker.startTracking(BLAST_DIR, Direction.UP.getId());
    }

    // ----- block state (for rendering / identity) -----

    public void setDisplayBlockState(BlockState state) {
        this.dataTracker.set(DISPLAY_STATE, Optional.ofNullable(state));
    }

    public BlockState getDisplayBlockState() {
        return this.dataTracker.get(DISPLAY_STATE).orElse(Blocks.AIR.getDefaultState());
    }

    // ✅ Compatibility with older code (your renderer calls getBlockState())
    public BlockState getBlockState() {
        return getDisplayBlockState();
    }

    // ----- power / tier -----

    public int getPower() {
        return this.dataTracker.get(POWER);
    }

    public void setPower(int power) {
        this.dataTracker.set(POWER, power);
    }

    // ----- blast direction -----

    public void setBlastDirection(Direction dir) {
        this.dataTracker.set(BLAST_DIR, (dir == null ? Direction.UP : dir).getId());
    }

    public Direction getBlastDirection() {
        return Direction.byId(this.dataTracker.get(BLAST_DIR));
    }

    // ✅ Base “fuse” for renderer scaling. Subclasses override with real fuse.
    public int getFuse() {
        return 9999; // so base entities don't do the swelling effect
    }

    // ----- networking -----

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    // ----- NBT -----

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("Power", getPower());
        nbt.putByte("BlastDir", (byte) getBlastDirection().getId());

        BlockState state = getDisplayBlockState();
        if (state != null) {
            nbt.put("DisplayState", NbtHelper.fromBlockState(state));
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        if (nbt.contains("Power")) setPower(nbt.getInt("Power"));

        if (nbt.contains("BlastDir", 1)) {
            setBlastDirection(Direction.byId(nbt.getByte("BlastDir")));
        } else {
            setBlastDirection(Direction.UP);
        }

        if (nbt.contains("DisplayState")) {
            BlockState state = NbtHelper.toBlockState(
                    getWorld().createCommandRegistryWrapper(RegistryKeys.BLOCK),
                    nbt.getCompound("DisplayState")
            );
            setDisplayBlockState(state);
        }
    }
}
