package parzival.cataclysm.client.fx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class CataclysmParticleHooks {

    private CataclysmParticleHooks() {}

    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    public static void pushForceLongDistance() {
        DEPTH.set(DEPTH.get() + 1);
    }

    public static void popForceLongDistance() {
        int d = DEPTH.get() - 1;
        if (d <= 0) {
            DEPTH.remove();
        } else {
            DEPTH.set(d);
        }
    }

    public static boolean forceLongDistance() {
        Integer d = DEPTH.get();
        return d != null && d > 0;
    }
}
