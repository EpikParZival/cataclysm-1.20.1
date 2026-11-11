package parzival.cataclysm.dreamscape;

import it.unimi.dsi.fastutil.ints.IntSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;

/**
 * Dreamscapes: places from the story a player can slip into in their sleep, alone, with nothing of theirs.
 *
 * <p>While someone is dreaming they have no powers, no abilities and no disabilities: the character gate
 * ({@code CharacterSpellBookAssigner.hasEquippedAssignedBook}) and the power grants
 * ({@code PowerSlots}) both answer no for a dreamer, and their book is in the stash with everything else.</p>
 *
 * @see DreamScenes the scenes, and how to add one
 * @see Dream what is taken and how it comes back
 */
public final class Dreamscape {

    private static final String VISITED_KEY = "CataclysmDreamsVisited";

    private Dreamscape() {
    }

    public static void register() {
        DreamTravel.register();
        DreamSleep.register();
        DreamscapeCommand.register();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            DreamscapeConfig.load();
            DreamTravel.reset();
            SceneBuilder.start(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            SceneBuilder.tick(server);
            DreamSleep.tick(server);
            DreamTravel.tick(server);
        });
    }

    /** No powers, abilities or disabilities while this is true. Cheap: a field on the player. */
    public static boolean isDreaming(ServerPlayerEntity player) {
        return ((DreamHolder) player).cataclysm$getDream() != null;
    }

    public static boolean isDreamWorld(World world) {
        return DreamScenes.byWorld(world.getRegistryKey()) != null;
    }

    /** From {@code WorldDreamSceneMixin}: about to change a block. */
    public static void beforeBlockChange(ServerWorld world, BlockPos pos) {
        if (!isDreamWorld(world) || SceneBuilder.isWriting(world)) return;
        SceneState.get(world).remember(world, pos);
    }

    public static void writeTo(DreamHolder holder, NbtCompound nbt) {
        Dream dream = holder.cataclysm$getDream();
        if (dream != null) nbt.put(Dream.NBT_KEY, dream.toNbt());
        IntSet visited = holder.cataclysm$getDreamsVisited();
        if (!visited.isEmpty()) nbt.putIntArray(VISITED_KEY, visited.toIntArray());
    }

    public static void readFrom(DreamHolder holder, NbtCompound nbt) {
        Dream dream = null;
        if (nbt.contains(Dream.NBT_KEY, NbtElement.COMPOUND_TYPE)) {
            dream = Dream.fromNbt(nbt.getCompound(Dream.NBT_KEY));
            if (dream == null) Cataclysm.LOGGER.error("[Dreamscape] a saved dream could not be read: {}", nbt.getCompound(Dream.NBT_KEY));
        }
        holder.cataclysm$setDream(dream);
        IntSet visited = holder.cataclysm$getDreamsVisited();
        visited.clear();
        for (int number : nbt.getIntArray(VISITED_KEY)) visited.add(number);
    }
}
