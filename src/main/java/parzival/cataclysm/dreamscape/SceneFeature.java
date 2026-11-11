package parzival.cataclysm.dreamscape;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/** What a scene does beyond being there: echoes, events, its own dangers. Every hook is optional. */
public interface SceneFeature {

    SceneFeature NONE = new SceneFeature() {
    };

    /** Just arrived, after the teleport. */
    default void onEnter(ServerPlayerEntity dreamer, ServerWorld world) {
    }

    /** Every tick of the dream. {@code ticks} counts from arrival. */
    default void tick(ServerPlayerEntity dreamer, ServerWorld world, long ticks) {
    }

    /** About to wake, still in the scene. */
    default void onWake(ServerPlayerEntity dreamer, ServerWorld world) {
    }
}
