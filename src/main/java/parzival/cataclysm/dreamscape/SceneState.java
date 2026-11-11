package parzival.cataclysm.dreamscape;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;
import org.jetbrains.annotations.Nullable;

/**
 * What a dream world holds about its own scene: which build of it is standing, and every block a visit
 * has changed, as it was before.
 *
 * <p>Kept in the dream world's own data, so deleting that dimension's folder also forgets the build and
 * it is put up again. The changes are saved too: a server that stops mid-dream still puts the scene back
 * the next time it starts.</p>
 */
final class SceneState extends PersistentState {

    private static final String KEY = "cataclysm_dreamscape";

    /** Of the export and the scene's build rules; 0 when nothing has been built. */
    long fingerprint;

    /** What the build covers, in world coordinates. */
    @Nullable
    BlockBox built;

    /** Position to {@code {State, Nbt}} as it was before the visit touched it. */
    final Long2ObjectLinkedOpenHashMap<NbtCompound> changes = new Long2ObjectLinkedOpenHashMap<>();

    static SceneState get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(SceneState::fromNbt, SceneState::new, KEY);
    }

    void remember(ServerWorld world, BlockPos pos) {
        long key = pos.asLong();
        if (changes.containsKey(key)) return;

        NbtCompound before = new NbtCompound();
        before.put("State", NbtHelper.fromBlockState(world.getBlockState(pos)));
        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity != null) before.put("Nbt", blockEntity.createNbt());
        changes.put(key, before);
        markDirty();
    }

    private static SceneState fromNbt(NbtCompound nbt) {
        SceneState state = new SceneState();
        state.fingerprint = nbt.getLong("Fingerprint");
        if (nbt.contains("Built", NbtElement.INT_ARRAY_TYPE)) {
            int[] box = nbt.getIntArray("Built");
            if (box.length == 6) state.built = new BlockBox(box[0], box[1], box[2], box[3], box[4], box[5]);
        }
        NbtList changes = nbt.getList("Changes", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < changes.size(); i++) {
            NbtCompound change = changes.getCompound(i);
            state.changes.put(change.getLong("Pos"), change.getCompound("Before"));
        }
        return state;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putLong("Fingerprint", fingerprint);
        if (built != null) {
            nbt.putIntArray("Built", new int[]{built.getMinX(), built.getMinY(), built.getMinZ(),
                    built.getMaxX(), built.getMaxY(), built.getMaxZ()});
        }
        NbtList list = new NbtList();
        for (Long2ObjectMap.Entry<NbtCompound> entry : changes.long2ObjectEntrySet()) {
            NbtCompound change = new NbtCompound();
            change.putLong("Pos", entry.getLongKey());
            change.put("Before", entry.getValue());
            list.add(change);
        }
        nbt.put("Changes", list);
        return nbt;
    }
}
