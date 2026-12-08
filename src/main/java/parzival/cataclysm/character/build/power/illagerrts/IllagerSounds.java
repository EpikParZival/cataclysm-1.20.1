package parzival.cataclysm.character.build.power.illagerrts;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import parzival.cataclysm.Cataclysm;

/**
 * The Illager RTS's own sounds (2026-12-08: "the sounds need a compete custom rework"), synthesised as Sorcery's were
 * (see {@code assets/cataclysm/sounds/illager}), each laid over a vanilla layer or two where one fits. Mono, so they
 * are placed where they are played.
 *
 * <ul>
 *   <li>The raid's: {@link #WAR_DRUM} (three hits), {@link #SNARE}, {@link #HORN_CALL} (a rising two-note call),
 *       {@link #HORN_LOW} (one long falling note), {@link #VICTORY} (a minor horn fanfare over drums and a roll),
 *       {@link #GUARD_SUMMON} (chains and a drum), {@link #BOWSTRING}, {@link #FIRE_WHOOSH}, {@link #BELLOW} (a
 *       growl under a ravager's roar).</li>
 *   <li>The commander's: {@link #ORDER} (a quill and a knock), {@link #BUILD_DONE} (a hammer and a bell).</li>
 *   <li>The Duskbinder's: {@link #WARD_RAISE}, {@link #WARD_CRACK} (three), {@link #WARD_SHATTER},
 *       {@link #WARD_NOTE} (a glass tone, played at pitches), {@link #DUSK_CAST}, {@link #FANG_SNAP}.</li>
 *   <li>The Illusioner's, Sorcery's kind in his register: {@link #CAPTAIN_READY} (a rising arcane breath, readying his
 *       beam), {@link #CAPTAIN_ANSWER} (his beam out), {@link #STARBOW_DRAW}, {@link #STAR_ARROW} (two),
 *       {@link #STAR_BURST}, {@link #FISSURE_CRACK}, {@link #FISSURE_ERUPT}.</li>
 * </ul>
 */
public final class IllagerSounds {

    public static final SoundEvent WAR_DRUM = of("illager.war_drum");
    public static final SoundEvent SNARE = of("illager.snare");
    public static final SoundEvent HORN_CALL = of("illager.horn_call");
    public static final SoundEvent HORN_LOW = of("illager.horn_low");
    public static final SoundEvent VICTORY = of("illager.victory");
    public static final SoundEvent ORDER = of("illager.order");
    public static final SoundEvent BUILD_DONE = of("illager.build_done");
    public static final SoundEvent GUARD_SUMMON = of("illager.guard_summon");
    public static final SoundEvent BOWSTRING = of("illager.bowstring");
    public static final SoundEvent FIRE_WHOOSH = of("illager.fire_whoosh");
    public static final SoundEvent BELLOW = of("illager.bellow");
    public static final SoundEvent WARD_RAISE = of("illager.ward_raise");
    public static final SoundEvent WARD_CRACK = of("illager.ward_crack");
    public static final SoundEvent WARD_SHATTER = of("illager.ward_shatter");
    public static final SoundEvent WARD_NOTE = of("illager.ward_note");
    public static final SoundEvent DUSK_CAST = of("illager.dusk_cast");
    public static final SoundEvent FANG_SNAP = of("illager.fang_snap");
    public static final SoundEvent CAPTAIN_READY = of("illager.captain_ready");
    public static final SoundEvent CAPTAIN_ANSWER = of("illager.captain_answer");
    public static final SoundEvent STARBOW_DRAW = of("illager.starbow_draw");
    public static final SoundEvent STAR_ARROW = of("illager.star_arrow");
    public static final SoundEvent STAR_BURST = of("illager.star_burst");
    public static final SoundEvent FISSURE_CRACK = of("illager.fissure_crack");
    public static final SoundEvent FISSURE_ERUPT = of("illager.fissure_erupt");

    private IllagerSounds() {
    }

    private static SoundEvent of(String name) {
        return Registry.register(Registries.SOUND_EVENT, Cataclysm.id(name), SoundEvent.of(Cataclysm.id(name)));
    }

    /** Registers them all, at start-up, before anything plays one. */
    public static void register() {
    }
}
