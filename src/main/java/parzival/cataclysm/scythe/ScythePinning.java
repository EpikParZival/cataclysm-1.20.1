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
import java.util.Map;
import java.util.UUID;

public final class ScythePinning {
    private static final Map<UUID, PinnedEntry> PINNED_ENTITIES = new HashMap<>();
    private static final Map<UUID, Vec3d> CLIENT_PINNED_POSITIONS = new HashMap<>();
    private static final Map<UUID, Integer> INSIDE_WALL_SUPPRESSION_UNTIL = new HashMap<>();
    private static final int UNPINNED_INSIDE_WALL_GRACE_TICKS = 12;

    private ScythePinning() {
    }

    public static boolean isPlayerPinned(PlayerEntity player) {
        return player != null && isEntityPinned(player);
    }

    public static boolean isEntityPinned(LivingEntity entity) {
        if (entity == null) return false;

        if (entity.getWorld().isClient) {
            return getClientPinnedScythe(entity) != null;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry == null || entry.scythe == null || entry.scythe.isRemoved()) {
            PINNED_ENTITIES.remove(entity.getUuid());
            return false;
        }

        return entry.scythe.isEntityPinned(entity);
    }

    public static Vec3d getPinnedPosition(LivingEntity entity) {
        if (entity == null) return null;

        if (entity.getWorld().isClient) {
            ThrownScytheEntity scythe = getClientPinnedScythe(entity);
            if (scythe == null) {
                CLIENT_PINNED_POSITIONS.remove(entity.getUuid());
                return null;
            }

            // Prefer the pin position synced from the server: freezing at the
            // local position would leave the player standing where they were
            // hit instead of pinned against the wall.
            Vec3d synced = scythe.getClientPinnedEntityPosition();
            if (synced != null) {
                CLIENT_PINNED_POSITIONS.put(entity.getUuid(), synced);
                return synced;
            }
            return CLIENT_PINNED_POSITIONS.computeIfAbsent(entity.getUuid(), ignored -> entity.getPos());
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry == null || entry.scythe == null || entry.scythe.isRemoved()) return null;
        return entry.position;
    }

    public static ThrownScytheEntity getPinnedScythe(LivingEntity entity) {
        if (entity == null) return null;

        if (entity.getWorld().isClient) {
            return getClientPinnedScythe(entity);
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry == null || entry.scythe == null || entry.scythe.isRemoved()) {
            PINNED_ENTITIES.remove(entity.getUuid());
            return null;
        }

        return entry.scythe;
    }

    public static float getPinnedBodyYaw(PlayerEntity player) {
        ThrownScytheEntity scythe = getPinnedScythe(player);
        if (scythe == null) return normalizeDegrees(player.bodyYaw);
        return getBodyYawFacingAwayFromWall(scythe.getStuckFace(), player.bodyYaw);
    }

    public static float clampPinnedHeadYaw(PlayerEntity player, float requestedYaw) {
        if (player == null) return requestedYaw;

        float bodyYaw = getPinnedBodyYaw(player);
        float maxTurn = (float) ScytheHurlingConfig.get().pinning.maximumPinnedHeadTurnDegrees;
        float delta = MathHelper.wrapDegrees(requestedYaw - bodyYaw);
        delta = MathHelper.clamp(delta, -maxTurn, maxTurn);
        return normalizeDegrees(bodyYaw + delta);
    }

    public static float clampPinnedHeadPitch(float requestedPitch) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
        float up = (float) pinning.maximumPinnedHeadPitchUpDegrees;
        float down = (float) pinning.maximumPinnedHeadPitchDownDegrees;
        return MathHelper.clamp(requestedPitch, -up, down);
    }

    public static float getBodyYawFacingAwayFromWall(Direction wallFace, float fallbackYaw) {
        ScytheHurlingConfig.Pinning pinning = ScytheHurlingConfig.get().pinning;
        return switch (wallFace) {
            case NORTH -> normalizeDegrees((float) pinning.pinnedBodyYawNorth);
            case SOUTH -> normalizeDegrees((float) pinning.pinnedBodyYawSouth);
            case WEST -> normalizeDegrees((float) pinning.pinnedBodyYawWest);
            case EAST -> normalizeDegrees((float) pinning.pinnedBodyYawEast);
            default -> normalizeDegrees(fallbackYaw);
        };
    }

    public static void registerPinned(LivingEntity entity, ThrownScytheEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || entity.getWorld().isClient) return;
        PINNED_ENTITIES.put(entity.getUuid(), new PinnedEntry(scythe, position));
        INSIDE_WALL_SUPPRESSION_UNTIL.remove(entity.getUuid());
    }

    public static void updatePinnedPosition(LivingEntity entity, Vec3d position) {
        if (entity == null || position == null) return;

        if (entity.getWorld().isClient) {
            CLIENT_PINNED_POSITIONS.put(entity.getUuid(), position);
            return;
        }

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry != null) {
            entry.position = position;
        }
    }

    public static void clearClientPinnedPosition(LivingEntity entity) {
        if (entity != null && entity.getWorld().isClient) {
            CLIENT_PINNED_POSITIONS.remove(entity.getUuid());
        }
    }

    public static void unregisterPinned(LivingEntity entity, ThrownScytheEntity scythe) {
        if (entity == null || entity.getWorld().isClient) return;

        PinnedEntry entry = PINNED_ENTITIES.get(entity.getUuid());
        if (entry != null && (scythe == null || entry.scythe == scythe)) {
            PINNED_ENTITIES.remove(entity.getUuid());
            INSIDE_WALL_SUPPRESSION_UNTIL.put(entity.getUuid(), entity.age + UNPINNED_INSIDE_WALL_GRACE_TICKS);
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
        ThrownScytheEntity scythe = getPinnedScythe(player);
        if (scythe != null) {
            scythe.recordPinnedJumpEscape(player);
        }
    }

    public static boolean shouldSuppressInsideWall(LivingEntity entity) {
        if (entity == null) return false;
        if (isEntityPinned(entity)) return true;

        Integer until = INSIDE_WALL_SUPPRESSION_UNTIL.get(entity.getUuid());
        if (until == null) return false;

        if (entity.age <= until) {
            return true;
        }

        INSIDE_WALL_SUPPRESSION_UNTIL.remove(entity.getUuid());
        return false;
    }

    private static ThrownScytheEntity getClientPinnedScythe(LivingEntity entity) {
        double range = ScytheHurlingConfig.get().escape.pinnedScytheSearchRange;
        for (ThrownScytheEntity scythe : entity.getWorld().getEntitiesByClass(
                ThrownScytheEntity.class,
                entity.getBoundingBox().expand(range),
                candidate -> candidate != null && !candidate.isRemoved()
        )) {
            if (scythe.isClientPinnedEntity(entity)) {
                return scythe;
            }
        }
        return null;
    }

    private static float normalizeDegrees(float value) {
        return MathHelper.wrapDegrees(value);
    }

    private static final class PinnedEntry {
        private final ThrownScytheEntity scythe;
        private Vec3d position;

        private PinnedEntry(ThrownScytheEntity scythe, Vec3d position) {
            this.scythe = scythe;
            this.position = position;
        }
    }
}
