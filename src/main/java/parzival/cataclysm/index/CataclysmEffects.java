package parzival.cataclysm.index;

import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.effect.CursedPhoenixEffect;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class CataclysmEffects {
    public static final StatusEffect CURSED_PHOENIX = new CursedPhoenixEffect();

    public static void registerCataclysmEffects() {
        Registry.register(Registries.STATUS_EFFECT, new Identifier(Cataclysm.MOD_ID, "cursed_phoenix"), CURSED_PHOENIX);
    }
}
