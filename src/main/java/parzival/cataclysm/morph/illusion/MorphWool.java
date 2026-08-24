package parzival.cataclysm.morph.illusion;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import parzival.cataclysm.morph.MorphNetworking;

/**
 * Whether a sheep morph is currently shorn.
 *
 * <p>Rides the existing illusion packet rather than earning one of its own: it is exactly the same
 * shape of state as the creeper fuse — a boolean the server owns and every watching client needs in
 * order to draw the proxy correctly.</p>
 *
 * <p>Not persisted. Wool grows back when the morph ends, which is one fewer thing to save and reads
 * as the costume resetting rather than as a haircut following you around.</p>
 */
public final class MorphWool {

    private static final Set<UUID> SHEARED = new HashSet<>();

    private MorphWool() {}

    public static boolean isSheared(ServerPlayerEntity player) {
        return SHEARED.contains(player.getUuid());
    }

    public static void setSheared(ServerPlayerEntity player, boolean sheared) {
        boolean changed = sheared ? SHEARED.add(player.getUuid()) : SHEARED.remove(player.getUuid());
        if (changed) {
            MorphNetworking.broadcastIllusion(player, MorphNetworking.ILLUSION_SHEARED, sheared);
        }
    }

    /** The {@code X} action for a sheep: shear yourself, or grow it back. */
    public static void toggle(ServerPlayerEntity player) {
        boolean nowSheared = !isSheared(player);
        setSheared(player, nowSheared);

        player.getWorld().playSoundFromEntity(null, player,
                nowSheared ? SoundEvents.ENTITY_SHEEP_SHEAR : SoundEvents.ENTITY_SHEEP_AMBIENT,
                SoundCategory.NEUTRAL, 1.0F, 1.0F);
    }

    /** Called when a morph ends, so the next sheep starts woolly. */
    public static void clear(ServerPlayerEntity player) {
        setSheared(player, false);
    }

    /** Re-sends the shorn state to a viewer who just started tracking. */
    public static void sendTo(ServerPlayerEntity viewer, ServerPlayerEntity subject) {
        if (isSheared(subject)) {
            MorphNetworking.sendIllusionTo(viewer, subject, MorphNetworking.ILLUSION_SHEARED, true);
        }
    }
}
