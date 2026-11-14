package parzival.cataclysm.character.build.power.firedamage;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Fire damage: takes far less damage from fire ({@link FireDamage}, which the characters that have it still switch on themselves). */
public final class FireDamagePower extends Power {

    public static final FireDamagePower INSTANCE = new FireDamagePower();

    private FireDamagePower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/fire_damage"));
    }

    @Override
    public Text name() {
        return Text.literal("Fire Damage");
    }
}
