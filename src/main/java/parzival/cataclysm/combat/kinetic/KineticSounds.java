package parzival.cataclysm.combat.kinetic;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import parzival.cataclysm.Cataclysm;

/**
 * Kinetic damage's and telekinesis's own sounds (2026-10-22, synthesised: see {@code assets/cataclysm/sounds/kinetic}),
 * layered with vanilla's where they are played.
 *
 * <ul>
 *   <li>{@link #IMPACT}: a body stopped dead by a wall, a heavy low thud with a crack of stone in it.</li>
 *   <li>{@link #GRAB}: something taken hold of, a rising swell and a soft thump as it lifts.</li>
 *   <li>{@link #HOLD}: something held, a low hum warbling with overtones, looped where it is.</li>
 *   <li>{@link #THROW}: something thrown, a fast deep whoosh.</li>
 *   <li>{@link #PUSH}: the force pushed out, a deep pressure wave.</li>
 * </ul>
 */
public final class KineticSounds {

    public static final SoundEvent IMPACT = of("kinetic.impact");
    public static final SoundEvent GRAB = of("kinetic.grab");
    public static final SoundEvent HOLD = of("kinetic.hold");
    public static final SoundEvent THROW = of("kinetic.throw");
    public static final SoundEvent PUSH = of("kinetic.push");

    private KineticSounds() {
    }

    private static SoundEvent of(String name) {
        return Registry.register(Registries.SOUND_EVENT, Cataclysm.id(name), SoundEvent.of(Cataclysm.id(name)));
    }

    /** Loads the class, which registers them; on both sides. */
    public static void register() {
    }
}
