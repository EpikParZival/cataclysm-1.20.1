package parzival.cataclysm.scythe;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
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
        if (entity == null) {
            return false;
        }

        if (entity.getWorld().isClient) {
            return getClientPinnedScythe(entity) != null;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        return entry != null && entry.isValidFor(entity);
    }

    public static Vec3d getPinnedPosition(LivingEntity entity) {
        if (entity == null || entity.getWorld().isClient) {
            return null;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        return entry != null && entry.isValidFor(entity) ? entry.position : null;
    }

    public static ThrownScytheEntity getPinnedScythe(LivingEntity entity) {
        if (entity == null) {
            return null;
        }

        if (entity.getWorld().isClient) {
            return getClientPinnedScythe(entity);
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        return entry != null && entry.isValidFor(entity) ? entry.scythe : null;
    }

    public static float getPinnedBodyYaw(PlayerEntity player) {
        ThrownScytheEntity scythe = getPinnedScythe(player);
        return scythe == null ? player.bodyYaw : getBodyYawFacingAwayFromWall(scythe.getStuckFace(), player.bodyYaw);
    }

    public static float clampPinnedHeadYaw(PlayerEntity player, float requestedYaw) {
        ThrownScytheEntity scythe = getPinnedScythe(player);
        if (scythe == null) {
            return requestedYaw;
        }

        float bodyYaw = getBodyYawFacingAwayFromWall(scythe.getStuckFace(), player.bodyYaw);
        float limit = (float) ScytheHurlingConfig.get().pinning.maximumPinnedHeadTurnDegrees;
        float delta = MathHelper.wrapDegrees(requestedYaw - bodyYaw);
        return bodyYaw + MathHelper.clamp(delta, -limit, limit);
    }

    public static float clampPinnedHeadPitch(float requestedPitch) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
        float maxUp = (float) pinning.maximumPinnedHeadPitchUpDegrees;
        float maxDown = (float) pinning.maximumPinnedHeadPitchDownDegrees;
        return MathHelper.clamp(requestedPitch, -maxUp, maxDown);
    }

    private static float getBodyYawFacingAwayFromWall(Direction wallFace, float fallbackYaw) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
        return switch (wallFace) {
            case NORTH -> (float) pinning.pinnedBodyYawNorth;
            case SOUTH -> (float) pinning.pinnedBodyYawSouth;
            case WEST -> (float) pinning.pinnedBodyYawWest;
            case EAST -> (float) pinning.pinnedBodyYawEast;
            default -> fallbackYaw;
        };
    }

    public static void registerPinned(LivingEntity entity, ThrownScytheEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || position == null || entity.getWorld().isClient) {
            return;
        }
        PINNED_ENTITIES.put(entity.getUuid(), new PinnedEntry(scythe, position));
    }

    public static void updatePinnedPosition(LivingEntity entity, ThrownScytheEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || position == null || entity.getWorld().isClient) {
            return;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry == null || entry.scythe != scythe || !entry.isValidFor(entity)) {
            registerPinned(entity, scythe, position);
            return;
        }

        entry.position = position;
    }

    public static void unregisterPinned(LivingEntity entity, ThrownScytheEntity scythe) {
        if (entity == null || scythe == null || entity.getWorld().isClient) {
            return;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry != null && entry.scythe == scythe) {
            PINNED_ENTITIES.remove(entity.getUuid());
        }
    }

    public static void unregisterScythe(ThrownScytheEntity scythe) {
        if (scythe == null || scythe.getWorld().isClient) {
            return;
        }

        Iterator<Map.Entry<UUID, PinnedEntry>> iterator = PINNED_ENTITIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PinnedEntry> entry = iterator.next();
            if (entry.getValue().scythe == scythe) {
                iterator.remove();
            }
        }
    }

    public static void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null || player.getWorld().isClient) {
            return;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(player.getUuid());
        if (entry != null && entry.isValidFor(player)) {
            entry.scythe.recordPinnedJumpEscape(player);
        }
    }

    private static ThrownScytheEntity getClientPinnedScythe(LivingEntity entity) {
        if (entity == null || !entity.getWorld().isClient) {
            return null;
        }

        List<ThrownScytheEntity> scythes = entity.getWorld().getEntitiesByClass(
                ThrownScytheEntity.class,
                entity.getBoundingBox().expand(32.0D),
                scythe -> scythe.isClientPinnedEntity(entity)
        );

        return scythes.isEmpty() ? null : scythes.get(0);
    }

    private static final class PinnedEntry {
        private final ThrownScytheEntity scythe;
        private Vec3d position;

        private PinnedEntry(ThrownScytheEntity scythe, Vec3d position) {
            this.scythe = scythe;
            this.position = position;
        }

        private boolean isValidFor(LivingEntity entity) {
            if (scythe == null || scythe.isRemoved() || !scythe.isAlive()) {
                return false;
            }
            if (entity == null || entity.isRemoved() || !entity.isAlive()) {
                return false;
            }
            return scythe.isEntityPinned(entity);
        }
    }
}
