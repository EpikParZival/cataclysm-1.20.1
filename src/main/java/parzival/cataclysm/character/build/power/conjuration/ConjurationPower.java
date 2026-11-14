package parzival.cataclysm.character.build.power.conjuration;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Conjuration: summoning temporary weapons (daggers) that vanish after a while or when dropped. Not built yet. */
public final class ConjurationPower extends Power {

    public static final ConjurationPower INSTANCE = new ConjurationPower();

    private ConjurationPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/conjuration"));
    }

    @Override
    public Text name() {
        return Text.literal("Conjuration");
    }
}
