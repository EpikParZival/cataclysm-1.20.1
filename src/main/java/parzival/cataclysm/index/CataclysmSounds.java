package parzival.cataclysm.index;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public class CataclysmSounds {

    public static final SoundEvent CATACLYSM_CHARGE = register("cataclysm_charge");
    public static final SoundEvent CATACLYSM_EXPLOSION_1 = register("cataclysm_explosion_1");
    public static final SoundEvent CATACLYSM_EXPLOSION_2 = register("cataclysm_explosion_2");

    private static SoundEvent register(String name) {
        Identifier id = new Identifier("cataclysm", name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {

    }
}
