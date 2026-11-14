package parzival.cataclysm.character.build.power.theft;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Theft: taking items or effects from a target. Not built yet. */
public final class TheftPower extends Power {

    public static final TheftPower INSTANCE = new TheftPower();

    private TheftPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/theft"));
    }

    @Override
    public Text name() {
        return Text.literal("Theft");
    }
}
