package parzival.cataclysm.index;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.effect.CursedPhoenixEffect;
import parzival.cataclysm.effect.KingsOmenEffect;

public class CataclysmEffects {
    public static final StatusEffect CURSED_PHOENIX = new CursedPhoenixEffect();
    public static final StatusEffect KINGS_OMEN = new KingsOmenEffect();

    public static void registerCataclysmEffects() {
        Registry.register(Registries.STATUS_EFFECT, new Identifier(Cataclysm.MOD_ID, "cursed_phoenix"), CURSED_PHOENIX);
        Registry.register(Registries.STATUS_EFFECT, new Identifier(Cataclysm.MOD_ID, "kings_omen"), KINGS_OMEN);
    }
}