package parzival.cataclysm.sounds;

public interface CataclysmSounds {} /* {
    Map<SoundEvent, Identifier> SOUND_EVENTS = new LinkedHashMap<>();

    SoundEvent MALIGOLD_SCYTHE_HIT = createSoundEvent();

    static void initialize() {
        SOUND_EVENTS.forEach((soundEvent, id) ->
                Registry.register(Registries.SOUND_EVENT, id, soundEvent)
        );
    }

    private static SoundEvent createSoundEvent() {
        Identifier id = new Identifier("cataclysm", "item.maligold_scythe.hit");
        SoundEvent soundEvent = SoundEvent.of(id);
        SOUND_EVENTS.put(soundEvent, id);
        return soundEvent;
    }

    static void registerCataclysmicSounds() {
    }
} */
