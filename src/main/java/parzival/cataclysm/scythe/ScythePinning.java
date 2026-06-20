package parzival.cataclysm.scythe;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class ScythePinning {
    private static final Map<UUID, PinnedEntry> PINNED_ENTITIES = new HashMap<>();

    private ScythePinning() {
    }

    public static boolean isPlayerPinned(PlayerEntity player) {
        return isEntityPinned(player);
    }

    public static boolean isEntityPinned(LivingEntity entity) {
        if (entity == null || entity.getWorld().isClient) return false;
        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        return entry != null && entry.isValidFor(entity);
    }

    public static Vec3d getPinnedPosition(LivingEntity entity) {
        if (entity == null || entity.getWorld().isClient) return null;
        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        return entry != null && entry.isValidFor(entity) ? entry.position : null;
    }

    public static void registerPinned(LivingEntity entity, ThrownScytheEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || position == null || entity.getWorld().isClient) return;
        PINNED_ENTITIES.put(entity.getUuid(), new PinnedEntry(scythe, position));
    }

    public static void updatePinnedPosition(LivingEntity entity, ThrownScytheEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || position == null || entity.getWorld().isClient) return;
        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry == null || entry.scythe != scythe || !entry.isValidFor(entity)) {
            registerPinned(entity, scythe, position);
            return;
        }
        entry.position = position;
    }

    public static void unregisterPinned(LivingEntity entity, ThrownScytheEntity scythe) {
        if (entity == null || scythe == null || entity.getWorld().isClient) return;
        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry != null && entry.scythe == scythe) {
            PINNED_ENTITIES.remove(entity.getUuid());
        }
    }

    public static void unregisterScythe(ThrownScytheEntity scythe) {
        if (scythe == null || scythe.getWorld().isClient) return;
        Iterator<Map.Entry<UUID, PinnedEntry>> iterator = PINNED_ENTITIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PinnedEntry> entry = iterator.next();
            if (entry.getValue().scythe == scythe) {
                iterator.remove();
            }
        }
    }

    public static void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null || player.getWorld().isClient) return;
        PinnedEntry entry = PINNED_ENTITIES.get(player.getUuid());
        if (entry != null && entry.isValidFor(player)) {
            entry.scythe.recordPinnedJumpEscape(player);
        }
    }

    private static final class PinnedEntry {
        private final ThrownScytheEntity scythe;
        private Vec3d position;

        private PinnedEntry(ThrownScytheEntity scythe, Vec3d position) {
            this.scythe = scythe;
            this.position = position;
        }

        private boolean isValidFor(LivingEntity entity) {
            if (scythe == null || scythe.isRemoved() || !scythe.isAlive()) return false;
            if (entity == null || entity.isRemoved() || !entity.isAlive()) return false;
            return scythe.isEntityPinned(entity);
        }
    }
}
