package parzival.cataclysm.power;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PowerBearerRegistry {
    private static final Map<UUID, Set<String>> UUID_POWERS = new HashMap<>();

    static {
        register(UUID.fromString("c37deccd-59ad-438a-9b97-7db2816b92ea"), PowerIds.PILLAGER_KING);
        // Replace this with Rafiu's real UUID.
    }

    private PowerBearerRegistry() {
    }

    public static void register(UUID uuid, String powerId) {
        UUID_POWERS.computeIfAbsent(uuid, ignored -> new HashSet<>()).add(powerId);
    }

    public static boolean hasPower(UUID uuid, String powerId) {
        return UUID_POWERS.getOrDefault(uuid, Collections.emptySet()).contains(powerId);
    }

    public static Set<String> getPowers(UUID uuid) {
        return new HashSet<>(UUID_POWERS.getOrDefault(uuid, Collections.emptySet()));
    }
}