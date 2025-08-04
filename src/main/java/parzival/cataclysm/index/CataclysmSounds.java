package parzival.cataclysm.index;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public class CataclysmSounds {

    public static final SoundEvent FOR_WHOM_INTRO = register("for_whom_intro");
    public static final SoundEvent FOR_WHOM_LOOP = register("for_whom_loop");
    public static final SoundEvent FOR_WHOM_ENDING = register("for_whom_ending");

    private static SoundEvent register(String name) {
        Identifier id = new Identifier("cataclysm", name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
        // This method is called in your mod initializer to trigger class loading
    }
}
