package parzival.cataclysm.character.build.domain.overlay.vampire.threshold;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.PersistentState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Who owns each threshold — a door or trapdoor — in one world.
 *
 * <p>Ownership is recorded when a player places a threshold ({@code BlockItemThresholdMixin}) or claims
 * an existing one with {@code /threshold claim}. Nothing else knows who built what: this server has no
 * claims mod, and a door carries no owner of its own. A threshold nobody placed after this was added —
 * world generation, WorldEdit, Axiom, every door already standing — is <b>unowned</b>, and an unowned
 * threshold bars nobody. That is deliberate: an abandoned house is no one's home.</p>
 *
 * <p>Keys are the {@link BlockPos#asLong} of the threshold's <em>lower</em> block, so a door is one
 * entry whichever half was clicked. Entries are dropped when the block is broken and, lazily, whenever a
 * lookup finds the block is no longer a threshold — an explosion or a piston leaves no event behind.</p>
 *
 * <p>A vanilla {@link PersistentState} rather than one of the mod's hand-written {@code .dat} files, so
 * it is saved with the world on every autosave and not only on a clean stop.</p>
 */
public final class ThresholdState extends PersistentState {

    private static final String KEY = "cataclysm_thresholds";
    private static final String ENTRIES = "Thresholds";
    private static final String POS = "Pos";
    private static final String OWNER = "Owner";

    private final Long2ObjectOpenHashMap<UUID> owners = new Long2ObjectOpenHashMap<>();

    /** Chunk → thresholds in it, so "every owned door near Scott" is a few map reads, not a full scan. */
    private final Long2ObjectOpenHashMap<LongOpenHashSet> byChunk = new Long2ObjectOpenHashMap<>();

    public static ThresholdState get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(ThresholdState::fromNbt, ThresholdState::new, KEY);
    }

    public static ThresholdState fromNbt(NbtCompound nbt) {
        ThresholdState state = new ThresholdState();
        NbtList list = nbt.getList(ENTRIES, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            if (entry.containsUuid(OWNER)) {
                state.put(entry.getLong(POS), entry.getUuid(OWNER));
            }
        }
        return state;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Long2ObjectMap.Entry<UUID> entry : owners.long2ObjectEntrySet()) {
            NbtCompound compound = new NbtCompound();
            compound.putLong(POS, entry.getLongKey());
            compound.putUuid(OWNER, entry.getValue());
            list.add(compound);
        }
        nbt.put(ENTRIES, list);
        return nbt;
    }

    @Nullable
    public UUID getOwner(long pos) {
        return owners.get(pos);
    }

    @Nullable
    public UUID getOwner(BlockPos pos) {
        return owners.get(pos.asLong());
    }

    public void setOwner(BlockPos pos, UUID owner) {
        UUID previous = put(pos.asLong(), owner);
        if (!owner.equals(previous)) {
            markDirty();
        }
    }

    public boolean remove(long pos) {
        if (owners.remove(pos) == null) {
            return false;
        }

        long chunk = chunkOf(pos);
        LongOpenHashSet inChunk = byChunk.get(chunk);
        if (inChunk != null) {
            inChunk.remove(pos);
            if (inChunk.isEmpty()) {
                byChunk.remove(chunk);
            }
        }
        markDirty();
        return true;
    }

    /**
     * Every owned threshold whose chunk lies within {@code radius} blocks of {@code center}, horizontally.
     * Fills {@code out} with positions; owners are read back through {@link #getOwner(long)}.
     */
    public void collectNear(BlockPos center, int radius, LongOpenHashSet out) {
        int minChunkX = (center.getX() - radius) >> 4;
        int maxChunkX = (center.getX() + radius) >> 4;
        int minChunkZ = (center.getZ() - radius) >> 4;
        int maxChunkZ = (center.getZ() + radius) >> 4;

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LongOpenHashSet inChunk = byChunk.get(ChunkPos.toLong(chunkX, chunkZ));
                if (inChunk == null) continue;
                for (LongIterator it = inChunk.iterator(); it.hasNext(); ) {
                    out.add(it.nextLong());
                }
            }
        }
    }

    public int size() {
        return owners.size();
    }

    private UUID put(long pos, UUID owner) {
        UUID previous = owners.put(pos, owner);
        byChunk.computeIfAbsent(chunkOf(pos), ignored -> new LongOpenHashSet()).add(pos);
        return previous;
    }

    private static long chunkOf(long pos) {
        return ChunkPos.toLong(BlockPos.unpackLongX(pos) >> 4, BlockPos.unpackLongZ(pos) >> 4);
    }
}
