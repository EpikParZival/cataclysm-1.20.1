package parzival.cataclysm.index;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.type.parzival.cursed_phoenix.effect.CursedPhoenixEffect;

public class CataclysmEffects {
    public static final StatusEffect CURSED_PHOENIX = new CursedPhoenixEffect();

    public static void registerCataclysmEffects() {
        Registry.register(Registries.STATUS_EFFECT, new Identifier(Cataclysm.MOD_ID, "cursed_phoenix"), CURSED_PHOENIX);
    }
}