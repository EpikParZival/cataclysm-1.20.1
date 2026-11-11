package parzival.cataclysm.combat.kinetic;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.jetbrains.annotations.Nullable;

/**
 * What a {@link CrookedBlock} was, and how it is crooked: pushed by {@link #offset}, tilted by {@link #tilt}
 * (degrees about x, y and z), since when, and until when ({@code -1} for good). Saved with the world and
 * sent to the clients, which draw it.
 */
public class CrookedBlockEntity extends BlockEntity {

    private BlockState original = Blocks.STONE.getDefaultState();
    private Vec3d offset = Vec3d.ZERO;
    private float tiltX;
    private float tiltY;
    private float tiltZ;
    private long since;
    private long until = -1L;

    public CrookedBlockEntity(BlockPos pos, BlockState state) {
        super(KineticBlocks.CROOKED_ENTITY, pos, state);
    }

    public BlockState original() {
        return original;
    }

    public Vec3d offset() {
        return offset;
    }

    public float tiltX() {
        return tiltX;
    }

    public float tiltY() {
        return tiltY;
    }

    public float tiltZ() {
        return tiltZ;
    }

    public long since() {
        return since;
    }

    public long until() {
        return until;
    }

    /** It is {@code original}, knocked as {@link CrookedBlock#crook} says. */
    void become(BlockState original, Vec3d offset, float tilt, long until, Random random) {
        this.original = original;
        this.offset = offset;
        this.tiltX = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.tiltY = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.tiltZ = (random.nextFloat() * 2.0F - 1.0F) * tilt;
        this.since = world != null ? world.getTime() : 0L;
        this.until = until;
        changed();
    }

    /** Struck again: deeper (up to half a block), more tilted, and as lasting as the harder of the two. */
    void strike(Vec3d more, float tilt, long until) {
        Vec3d deeper = offset.add(more.multiply(0.5D));
        if (deeper.length() > 0.5D) deeper = deeper.normalize().multiply(0.5D);
        this.offset = deeper;
        this.tiltX = MathHelper.clamp(tiltX * 1.3F, -15.0F, 15.0F);
        this.tiltZ = MathHelper.clamp(tiltZ * 1.3F, -15.0F, 15.0F);
        if (this.until >= 0L) this.until = until < 0L ? -1L : Math.max(this.until, until);
        changed();
    }

    /** A dent's time up: the block it was, back on the grid. */
    void serverTick() {
        if (world == null || until < 0L || world.getTime() < until) return;
        world.setBlockState(pos, original, Block.NOTIFY_ALL);
    }

    private void changed() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_ALL);
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.put("Original", NbtHelper.fromBlockState(original));
        nbt.putDouble("OffsetX", offset.x);
        nbt.putDouble("OffsetY", offset.y);
        nbt.putDouble("OffsetZ", offset.z);
        nbt.putFloat("TiltX", tiltX);
        nbt.putFloat("TiltY", tiltY);
        nbt.putFloat("TiltZ", tiltZ);
        nbt.putLong("Since", since);
        nbt.putLong("Until", until);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        if (nbt.contains("Original")) original = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), nbt.getCompound("Original"));
        offset = new Vec3d(nbt.getDouble("OffsetX"), nbt.getDouble("OffsetY"), nbt.getDouble("OffsetZ"));
        tiltX = nbt.getFloat("TiltX");
        tiltY = nbt.getFloat("TiltY");
        tiltZ = nbt.getFloat("TiltZ");
        since = nbt.getLong("Since");
        until = nbt.contains("Until") ? nbt.getLong("Until") : -1L;
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return createNbt();
    }
}
