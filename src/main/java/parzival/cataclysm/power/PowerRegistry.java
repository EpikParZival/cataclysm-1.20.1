package parzival.cataclysm.power;

import parzival.cataclysm.power.type.PillagerKingPower;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PowerRegistry {
    private static final Map<String, Power> REGISTERED_POWERS = new LinkedHashMap<>();

    private PowerRegistry() {
    }

    public static void bootstrap() {
        register(PillagerKingPower.INSTANCE);
    }

    public static void register(Power power) {
        REGISTERED_POWERS.put(power.getId(), power);
    }

    public static Power get(String id) {
        return REGISTERED_POWERS.get(id);
    }

    public static Collection<Power> values() {
        return Collections.unmodifiableCollection(REGISTERED_POWERS.values());
    }
}