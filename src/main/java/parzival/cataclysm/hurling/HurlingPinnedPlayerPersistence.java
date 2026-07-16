package parzival.cataclysm.hurling;

import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import parzival.cataclysm.hurling.entity.HurledWeaponEntity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class HurlingPinnedPlayerPersistence {
    private static final Map<UUID, OfflinePin> OFFLINE_PINS = new HashMap<>();
    private static final Set<UUID> RELEASED_WHILE_OFFLINE = new HashSet<>();

    private HurlingPinnedPlayerPersistence() {
    }

    public static void rememberOfflinePin(LivingEntity entity, HurledWeaponEntity scythe, Vec3d position) {
        if (entity == null || scythe == null || entity.getWorld().isClient) return;
        OFFLINE_PINS.put(entity.getUuid(), new OfflinePin(scythe, position == null ? entity.getPos() : position));
        RELEASED_WHILE_OFFLINE.remove(entity.getUuid());
    }

    public static void releaseOfflinePinsForScythe(HurledWeaponEntity scythe) {
        if (scythe == null) return;

        Iterator<Map.Entry<UUID, OfflinePin>> iterator = OFFLINE_PINS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, OfflinePin> entry = iterator.next();
            if (entry.getValue().scythe == scythe) {
                RELEASED_WHILE_OFFLINE.add(entry.getKey());
                iterator.remove();
            }
        }
    }

    public static void handlePlayerTick(ServerPlayerEntity player) {
        if (player == null || player.getWorld().isClient) return;

        UUID uuid = player.getUuid();
        OfflinePin offlinePin = OFFLINE_PINS.get(uuid);
        if (offlinePin != null) {
            HurledWeaponEntity scythe = offlinePin.scythe;
            if (scythe != null && !scythe.isRemoved()) {
                scythe.cataclysm$restorePinnedPlayer(player, offlinePin.position);
                OFFLINE_PINS.remove(uuid);
                return;
            }

            OFFLINE_PINS.remove(uuid);
            clearPinnedPhysics(player);
            return;
        }

        if (RELEASED_WHILE_OFFLINE.remove(uuid)) {
            clearPinnedPhysics(player);
            return;
        }

        if (player.age < 100 && player.hasNoGravity() && !player.isSpectator() && !player.getAbilities().flying && !HurlingPinning.isPlayerPinned(player)) {
            clearPinnedPhysics(player);
        }
    }

    private static void clearPinnedPhysics(ServerPlayerEntity player) {
        player.setVelocity(Vec3d.ZERO);
        player.fallDistance = 0.0F;
        player.setNoGravity(false);
        player.noClip = false;
    }

    private record OfflinePin(HurledWeaponEntity scythe, Vec3d position) {
    }
}
