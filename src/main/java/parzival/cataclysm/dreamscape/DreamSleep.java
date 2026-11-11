package parzival.cataclysm.dreamscape;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A night slept through can end in a dream: rarely, and instead of the morning.
 *
 * <p>Decided as the sleeper wakes, so the night itself is untouched — nobody holds up the skip by being
 * somewhere else, and the dreamer wakes from the dream beside their bed, in the morning. Going in waits a
 * tick, because waking happens while the world is still walking its list of sleepers.</p>
 */
final class DreamSleep {

    /** {@code PlayerEntity}'s own count for being properly asleep. */
    private static final int FULLY_ASLEEP = 100;

    private static final Set<UUID> WOKE = new LinkedHashSet<>();

    private DreamSleep() {
    }

    static void register() {
        EntitySleepEvents.STOP_SLEEPING.register((entity, sleepingPos) -> {
            if (!(entity instanceof ServerPlayerEntity player) || Dreamscape.isDreaming(player)) return;
            if (player.getSleepTimer() < FULLY_ASLEEP) return;
            // The night skip has already set the clock to morning when it wakes everyone. Up while it is
            // still night means they got out of bed.
            long time = player.getWorld().getTimeOfDay() % 24000L;
            if (time >= 12000L && time < 23000L) return;
            WOKE.add(player.getUuid());
        });
    }

    static void tick(MinecraftServer server) {
        if (WOKE.isEmpty()) return;
        List<UUID> woke = new ArrayList<>(WOKE);
        WOKE.clear();

        DreamscapeConfig config = DreamscapeConfig.get();
        if (!config.dreaming) return;
        for (UUID uuid : woke) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null || Dreamscape.isDreaming(player)) continue;
            if (player.getRandom().nextDouble() >= config.sleepChance) continue;
            DreamScene scene = pick(server, player);
            if (scene != null) DreamTravel.enter(player, scene);
        }
    }

    /** By tier, three times as likely if they have not been there yet; never one that is taken. */
    @Nullable
    static DreamScene pick(MinecraftServer server, ServerPlayerEntity player) {
        List<DreamScene> open = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int total = 0;
        for (DreamScene scene : DreamScenes.all()) {
            if (!DreamTravel.isFree(scene) || !SceneBuilder.isReady(server, scene)) continue;
            int weight = scene.tier().weight;
            if (!((DreamHolder) player).cataclysm$getDreamsVisited().contains(scene.number())) weight *= 3;
            open.add(scene);
            weights.add(weight);
            total += weight;
        }
        if (total == 0) return null;
        int roll = player.getRandom().nextInt(total);
        for (int i = 0; i < open.size(); i++) {
            roll -= weights.get(i);
            if (roll < 0) return open.get(i);
        }
        return null;
    }
}
