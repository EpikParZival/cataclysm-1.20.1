package parzival.cataclysm.scythe;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import parzival.cataclysm.scythe.config.ScytheHurlingConfig;
import parzival.cataclysm.scythe.entity.ThrownScytheEntity;

public final class ScythePinning {
    private static final double MIN_PIN_SEARCH_EXPANSION = 8.0D;

    private ScythePinning() {
    }

    public static boolean isPlayerPinned(PlayerEntity player) {
        return isEntityPinned(player);
    }

    public static boolean isEntityPinned(LivingEntity entity) {
        if (entity == null) return false;

        World world = entity.getWorld();
        double searchRange = Math.max(MIN_PIN_SEARCH_EXPANSION, ScytheHurlingConfig.get().escape.pinnedScytheSearchRange);
        Box searchBox = entity.getBoundingBox().expand(searchRange);

        for (ThrownScytheEntity scythe : world.getEntitiesByClass(ThrownScytheEntity.class, searchBox, Entity::isAlive)) {
            if (scythe.isEntityPinned(entity)) {
                return true;
            }
        }

        return false;
    }

    public static Vec3d getPinnedPosition(LivingEntity entity) {
        if (entity == null) return null;

        World world = entity.getWorld();
        if (world.isClient) return null;

        double searchRange = Math.max(MIN_PIN_SEARCH_EXPANSION, ScytheHurlingConfig.get().escape.pinnedScytheSearchRange);
        Box searchBox = entity.getBoundingBox().expand(searchRange);
        for (ThrownScytheEntity scythe : world.getEntitiesByClass(ThrownScytheEntity.class, searchBox, Entity::isAlive)) {
            Vec3d pinnedPosition = scythe.getPinnedPositionFor(entity);
            if (pinnedPosition != null) {
                return pinnedPosition;
            }
        }

        return null;
    }

    public static boolean enforcePinnedPlayerMovement(ServerPlayerEntity player, float requestedYaw, float requestedPitch) {
        if (player == null) return false;

        World world = player.getWorld();
        double searchRange = Math.max(MIN_PIN_SEARCH_EXPANSION, ScytheHurlingConfig.get().escape.pinnedScytheSearchRange);
        Box searchBox = player.getBoundingBox().expand(searchRange);
        for (ThrownScytheEntity scythe : world.getEntitiesByClass(ThrownScytheEntity.class, searchBox, Entity::isAlive)) {
            if (scythe.enforcePinnedPlayer(player, requestedYaw, requestedPitch)) {
                return true;
            }
        }

        return false;
    }

    public static void recordPinnedJumpEscape(PlayerEntity player) {
        if (player == null) return;

        World world = player.getWorld();
        if (world.isClient) return;

        double searchRange = ScytheHurlingConfig.get().escape.pinnedScytheSearchRange;
        Box searchBox = player.getBoundingBox().expand(searchRange);
        for (ThrownScytheEntity scythe : world.getEntitiesByClass(ThrownScytheEntity.class, searchBox, Entity::isAlive)) {
            if (scythe.isEntityPinned(player)) {
                scythe.recordPinnedJumpEscape(player);
                return;
            }
        }
    }
}
