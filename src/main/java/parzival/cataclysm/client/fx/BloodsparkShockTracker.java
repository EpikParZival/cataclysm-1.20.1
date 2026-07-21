package parzival.cataclysm.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import parzival.cataclysm.character.type.mackenzie.item.BloodsparkRodItem;

import java.util.HashSet;
import java.util.Set;

/**
 * Client-side record of who is currently caught in a Bloodspark arc, so the
 * renderer can make them judder (see {@code BloodsparkShockRenderMixin}).
 *
 * <p>Rebuilt once per client tick rather than per frame: the chain only changes on
 * ticks, and the entity render pass needs the set to already be populated. The
 * chain is recomputed from the same deterministic {@link BloodsparkRodItem#buildChain}
 * the server damages with, so no networking is involved.</p>
 */
@Environment(EnvType.CLIENT)
public final class BloodsparkShockTracker {

    private static final Set<Integer> SHOCKED = new HashSet<>();

    private BloodsparkShockTracker() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(BloodsparkShockTracker::refresh);
    }

    private static void refresh(MinecraftClient client) {
        SHOCKED.clear();
        if (client.world == null) return;

        for (PlayerEntity player : client.world.getPlayers()) {
            if (!player.isUsingItem()) continue;
            if (!(player.getActiveItem().getItem() instanceof BloodsparkRodItem)) continue;

            for (LivingEntity target : BloodsparkRodItem.buildChain(client.world, player)) {
                SHOCKED.add(target.getId());
            }
        }
    }

    public static boolean isShocked(Entity entity) {
        return !SHOCKED.isEmpty() && SHOCKED.contains(entity.getId());
    }
}
