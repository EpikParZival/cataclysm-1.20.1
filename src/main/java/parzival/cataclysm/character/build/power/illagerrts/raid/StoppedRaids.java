package parzival.cataclysm.character.build.power.illagerrts.raid;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

/** Tombstones keep raiders in unloaded chunks from returning after a raid is dismissed. */
public final class StoppedRaids extends PersistentState {
    private static final String STATE_KEY = "cataclysm_stopped_raids";
    private static final String RAID_TAG_PREFIX = "cataclysm_raid_id_";
    private final Set<Integer> ids = new HashSet<>();

    public static StoppedRaids get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(StoppedRaids::read, StoppedRaids::new, STATE_KEY);
    }
    public static StoppedRaids read(NbtCompound nbt) {
        StoppedRaids state = new StoppedRaids();
        for (int id : nbt.getIntArray("Stopped")) state.ids.add(id);
        return state;
    }
    @Override public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putIntArray("Stopped", ids.stream().mapToInt(Integer::intValue).toArray());
        return nbt;
    }
    public void add(int id) { if (ids.add(id)) markDirty(); }
    public boolean contains(int id) { return ids.contains(id); }

    public static void bind(Entity entity, int raidId) {
        entity.getCommandTags().removeIf(tag -> tag.startsWith(RAID_TAG_PREFIX));
        entity.addCommandTag(RAID_TAG_PREFIX + raidId);
    }
    public static boolean belongsTo(Entity entity, int raidId) {
        return entity.getCommandTags().contains(RAID_TAG_PREFIX + raidId);
    }
    public boolean shouldRemove(Entity entity) {
        for (String tag : entity.getCommandTags()) {
            if (!tag.startsWith(RAID_TAG_PREFIX)) continue;
            try {
                if (ids.contains(Integer.parseInt(tag.substring(RAID_TAG_PREFIX.length())))) return true;
            } catch (NumberFormatException ignored) { /* Ignore unrelated/malformed command tags. */ }
        }
        return false;
    }
}
