package parzival.cataclysm.compat;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import nl.enjarai.doabarrelroll.api.RollCamera;

/**
 * Do a Barrel Roll ({@code do_a_barrel_roll}), which banks and rolls an elytra flier's view (2026-12-13: "and even some
 * do a barrel rol compat with that"). Sorcery's stun knocks a flier out of the air and rolls their view as they fall
 * ({@code SorceryFall}); with this mod, the fall's roll goes on from however far its roll had them banked, the way they
 * were banking, and, while they fall, takes its roll off again so only the fall's shows (the mod eases its own back
 * level once the elytra folds, which would otherwise be added on top).
 *
 * <p>It rolls the view by turning the view matrix about Z by its camera's roll ({@link RollCamera}, mixed into
 * {@code Camera}); the fall turns the projection the same way, so the two add. Its API is compiled against a stub
 * (src/stubs) and named only in {@link Present}, loaded only with the mod there. Without it, or if its API is not what
 * 3.6.1's was, the roll is 0.</p>
 */
public final class DoABarrelRollCompat {

    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("do_a_barrel_roll");
    /** Its API was not what it should be: asked once, not every frame. */
    private static boolean broken;

    private DoABarrelRollCompat() {
    }

    /** How far Do a Barrel Roll turns the view this frame, in degrees; 0 without it. Client only. */
    public static float cameraRoll() {
        if (!PRESENT || broken) return 0.0F;
        try {
            return Present.roll();
        } catch (LinkageError | RuntimeException e) {
            broken = true;
            return 0.0F;
        }
    }

    /** The only class that names Do a Barrel Roll's API. */
    private static final class Present {
        static float roll() {
            Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
            return camera instanceof RollCamera roll ? roll.doABarrelRoll$getRoll() : 0.0F;
        }
    }
}
