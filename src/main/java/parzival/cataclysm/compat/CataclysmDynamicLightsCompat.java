package parzival.cataclysm.compat;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.util.math.MathHelper;
import parzival.cataclysm.entity.FallingSpinningBlockEntity;
import parzival.cataclysm.index.CataclysmEntities;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

public final class CataclysmDynamicLightsCompat implements ClientModInitializer {

    private static boolean registered = false;
    private static int attempts = 0;

    // Don’t keep trying forever if something is weird.
    private static final int MAX_ATTEMPTS = 200;

    @Override
    public void onInitializeClient() {
        tryRegister();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (registered) return;
            if (attempts++ >= MAX_ATTEMPTS) return;
            tryRegister();
        });
    }

    private static void tryRegister() {
        if (registered) return;

        boolean dynLightsPresent =
                FabricLoader.getInstance().isModLoaded("lambdynlights")
                        || FabricLoader.getInstance().isModLoaded("lambdynamiclights")
                        || FabricLoader.getInstance().isModLoaded("ryoamiclights");

        if (!dynLightsPresent) return;

        try {
            // Classic API class used by many versions/ports
            Class<?> handlersClass = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandlers");

            Method registerMethod = findRegisterMethod(handlersClass);
            if (registerMethod == null) return;

            Class<?> handlerInterface = registerMethod.getParameterTypes()[1];

            Object handlerProxy = Proxy.newProxyInstance(
                    handlerInterface.getClassLoader(),
                    new Class<?>[]{handlerInterface},
                    (proxy, method, args) -> {
                        // Handle Object methods safely
                        if (method.getDeclaringClass() == Object.class) {
                            return switch (method.getName()) {
                                case "toString" -> "CataclysmDynamicLightsCompatHandler";
                                case "hashCode" -> System.identityHashCode(proxy);
                                case "equals" -> proxy == (args != null && args.length > 0 ? args[0] : null);
                                default -> null;
                            };
                        }

                        // Compute luminance if the call involves our entity
                        int lum = 0;

                        Object firstArg = (args != null && args.length > 0) ? args[0] : null;
                        if (firstArg instanceof FallingSpinningBlockEntity fsb) {
                            if (!fsb.isSubmergedInWater()) {
                                BlockState state = fsb.getTrackedBlockState();
                                lum = MathHelper.clamp(state.getLuminance(), 0, 15);
                            }
                        }

                        // ✅ Return the correct type no matter what method Lamb/Ryoamic calls.
                        Class<?> rt = method.getReturnType();

                        if (rt == int.class || rt == Integer.class) {
                            return lum;
                        }
                        if (rt == boolean.class || rt == Boolean.class) {
                            // common pattern: “is lit / enabled / test(...)”
                            return lum > 0;
                        }
                        if (rt == float.class || rt == Float.class) {
                            return (float) lum;
                        }
                        if (rt == double.class || rt == Double.class) {
                            return (double) lum;
                        }
                        if (rt == long.class || rt == Long.class) {
                            return (long) lum;
                        }
                        if (rt == short.class || rt == Short.class) {
                            return (short) lum;
                        }
                        if (rt == byte.class || rt == Byte.class) {
                            return (byte) lum;
                        }
                        if (rt == void.class) {
                            return null;
                        }

                        // Last-resort: don’t crash, just return null.
                        return null;
                    }
            );

            EntityType<?> type = CataclysmEntities.FALLING_SPINNING_BLOCK;
            registerMethod.invoke(null, type, handlerProxy);

            registered = true;
        } catch (Throwable ignored) {
            // If API changed / not present / blocked, just do nothing.
        }
    }

    /**
     * Finds the correct registerDynamicLightHandler overload:
     * - (EntityType, <interface>)
     * - where that interface has an int-returning “entity -> luminance” method.
     */
    private static Method findRegisterMethod(Class<?> handlersClass) {
        for (Method m : handlersClass.getMethods()) {
            if (!m.getName().equals("registerDynamicLightHandler")) continue;

            Class<?>[] p = m.getParameterTypes();
            if (p.length != 2) continue;

            if (!EntityType.class.isAssignableFrom(p[0])) continue;
            if (!p[1].isInterface()) continue;

            // Must have an int-returning method that takes 1 arg (Entity or Object)
            if (findIntEntityMethod(p[1]) == null) continue;

            return m;
        }
        return null;
    }

    private static Method findIntEntityMethod(Class<?> iface) {
        Method best = null;

        for (Method m : iface.getMethods()) {
            Class<?> rt = m.getReturnType();
            Class<?>[] params = m.getParameterTypes();

            if (params.length != 1) continue;
            if (!(rt == int.class || rt == Integer.class)) continue;

            // Many APIs use Entity, some use Object (ToIntFunction style).
            if (!(Entity.class.isAssignableFrom(params[0]) || params[0] == Object.class)) continue;

            String name = m.getName().toLowerCase();
            // Prefer “getLuminance/getLightLevel/applyAsInt” if present
            int score = 0;
            if (name.contains("lumin")) score += 3;
            if (name.contains("light")) score += 2;
            if (name.contains("applyasint")) score += 2;
            if (name.contains("get")) score += 1;

            if (best == null) {
                best = m;
            } else {
                String bestName = best.getName().toLowerCase();
                int bestScore = 0;
                if (bestName.contains("lumin")) bestScore += 3;
                if (bestName.contains("light")) bestScore += 2;
                if (bestName.contains("applyasint")) bestScore += 2;
                if (bestName.contains("get")) bestScore += 1;

                if (score > bestScore) best = m;
            }
        }

        return best;
    }
}
