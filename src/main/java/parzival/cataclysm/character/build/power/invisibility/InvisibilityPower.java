package parzival.cataclysm.character.build.power.invisibility;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Invisibility: going unseen, slipping out of grabs and traps. Not built yet. */
public final class InvisibilityPower extends Power {

    public static final InvisibilityPower INSTANCE = new InvisibilityPower();

    private InvisibilityPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/invisibility"));
    }

    @Override
    public Text name() {
        return Text.literal("Invisibility");
    }
}
