package parzival.cataclysm.character.build.power.sorcery;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import parzival.cataclysm.Cataclysm;

/**
 * Sorcery's own sounds, made for it (2026-10-20, synthesised: see {@code assets/cataclysm/sounds/sorcery}),
 * layered with vanilla's wherever those are played.
 *
 * <ul>
 *   <li>{@link #CLASH_AMBIENCE}: the clash's score, a cinematic bed of drones, a slow drum and a shimmer,
 *       looped for as long as a clash is near. Played on the players' volume, not music's, so turning the
 *       music off does not take it away ({@code SorceryAudio}).</li>
 *   <li>{@link #CLASH_RISER}: an endlessly rising tone under it, louder the harder the clash is fought.</li>
 *   <li>{@link #CLASH_START}, {@link #CLASH_LOST}: the beams locking (a braam and an impact), and breaking
 *       into whoever lost.</li>
 *   <li>{@link #OVERLOAD_CHARGE}, {@link #OVERLOAD_BLAST}: five in a clash, swelling, and going off.</li>
 *   <li>{@link #BEAM_HUM}, {@link #MEND}: the meeting point's crackling hum and the mending bubble's
 *       chorus, both looped where they are.</li>
 *   <li>{@link #HIT_PERFECT} and the rest: the circles' hits, heard by the striker.</li>
 *   <li>{@link #RIPOSTE}: a parry's answer landing.</li>
 *   <li>{@link #COMBO}, {@link #COMBO_RANK}, {@link #COMBO_BREAK} (2026-10-21): the chain's, on its HUD, heard
 *       by the caster alone: a soft pluck each link, played higher as it grows; two rising notes and a
 *       shimmer for a rank; a soft falling note for a chain broken.</li>
 *   <li>{@link #IMPACT}: a move of the chain landing (a kick, a kickback, a smash), a low punch under
 *       vanilla's hit, so it is felt.</li>
 *   <li>{@link #FINALE}, {@link #FINALE_RAIN} (2026-10-21): a clash of five's crystal after it has gone off:
 *       eight seconds of it growing on, the overlays closing in faster and faster, and the implosion, cut
 *       at the burst; then the magic raining down, bells over a soft pad, ten seconds.</li>
 * </ul>
 */
public final class SorcerySounds {

    public static final SoundEvent CLASH_AMBIENCE = of("sorcery.clash_ambience");
    public static final SoundEvent CLASH_RISER = of("sorcery.clash_riser");
    public static final SoundEvent CLASH_START = of("sorcery.clash_start");
    public static final SoundEvent CLASH_LOST = of("sorcery.clash_lost");
    public static final SoundEvent OVERLOAD_CHARGE = of("sorcery.overload_charge");
    public static final SoundEvent OVERLOAD_BLAST = of("sorcery.overload_blast");
    public static final SoundEvent BEAM_HUM = of("sorcery.beam_hum");
    public static final SoundEvent MEND = of("sorcery.mend");
    public static final SoundEvent HIT_PERFECT = of("sorcery.hit_perfect");
    public static final SoundEvent HIT_GOOD = of("sorcery.hit_good");
    public static final SoundEvent HIT_OK = of("sorcery.hit_ok");
    public static final SoundEvent HIT_MISS = of("sorcery.hit_miss");
    public static final SoundEvent RIPOSTE = of("sorcery.riposte");
    public static final SoundEvent COMBO = of("sorcery.combo");
    public static final SoundEvent COMBO_RANK = of("sorcery.combo_rank");
    public static final SoundEvent COMBO_BREAK = of("sorcery.combo_break");
    public static final SoundEvent IMPACT = of("sorcery.impact");
    public static final SoundEvent FINALE = of("sorcery.finale");
    public static final SoundEvent FINALE_RAIN = of("sorcery.finale_rain");

    private SorcerySounds() {
    }

    private static SoundEvent of(String name) {
        return Registry.register(Registries.SOUND_EVENT, Cataclysm.id(name), SoundEvent.of(Cataclysm.id(name)));
    }

    /** Loads the class, which registers them; from {@code Sorcery.register()}, on both sides. */
    static void register() {
    }
}
