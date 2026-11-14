package parzival.cataclysm.character.build.power.scorchedearth;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.Power;

import java.util.List;

/** Scorched Earth as a power of a character's build: the hotbar power {@link ScorchedEarth}. */
public final class ScorchedEarthPower extends Power {

    public static final ScorchedEarthPower INSTANCE = new ScorchedEarthPower();

    private ScorchedEarthPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/scorched_earth"));
    }

    @Override
    public Text name() {
        return Text.literal("Scorched Earth");
    }

    @Override
    public List<CharacterPower> hotbarActions() {
        return List.of(ScorchedEarth.INSTANCE);
    }
}
