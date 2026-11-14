package parzival.cataclysm.character.build.power.morphing;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Whether a morph is lying down.
 *
 * <p>The second half of a pair. Sneak settles a form — a wolf sits, a panda rolls over — and needs no
 * state at all, because sneaking is already on the wire for every player (see {@code MorphPoses}).
 * Lying down has no such flag to borrow, so it gets one: held while the key is down, announced on the
 * illusion channel, which is the same shape of thing as a shorn sheep or a lit creeper.</p>
 *
 * <p>Not persisted, for the same reason the wool is not: a morph that ended lying down should not come
 * back lying down, and there is nothing here worth saving.</p>
 */
public final class MorphResting {

    private static final Set<UUID> LYING = new HashSet<>();

    private MorphResting() {}

    public static boolean isLying(ServerPlayerEntity player) {
        return LYING.contains(player.getUuid());
    }

    public static void setLying(ServerPlayerEntity player, boolean lying) {
        boolean changed = lying ? LYING.add(player.getUuid()) : LYING.remove(player.getUuid());
        if (changed) {
            MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_LYING, lying);
        }
    }

    /** Called when a morph ends, so the next form starts on its feet. */
    public static void clear(ServerPlayerEntity player) {
        setLying(player, false);
    }

    /** Re-sends the pose to a viewer who just started tracking. */
    public static void sendTo(ServerPlayerEntity viewer, ServerPlayerEntity subject) {
        if (isLying(subject)) {
            MorphNetworking.sendIllusionTo(viewer, subject, MorphNetworking.ILLUSION_LYING, true);
        }
    }
}
