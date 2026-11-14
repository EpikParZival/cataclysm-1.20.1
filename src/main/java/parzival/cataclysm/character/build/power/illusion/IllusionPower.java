package parzival.cataclysm.character.build.power.illusion;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Illusion: decoys of the caster and fake sounds. Not built yet. */
public final class IllusionPower extends Power {

    public static final IllusionPower INSTANCE = new IllusionPower();

    private IllusionPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/illusion"));
    }

    @Override
    public Text name() {
        return Text.literal("Illusion");
    }
}
