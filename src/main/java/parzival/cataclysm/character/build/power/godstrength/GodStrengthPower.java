package parzival.cataclysm.character.build.power.godstrength;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/**
 * God strength as a power of a character's build: what {@link GodAbility} gives every god. No hotbar actions, and not
 * seen through a domain: a god's strength is not tied to one.
 */
public final class GodStrengthPower extends Power {

    public static final GodStrengthPower INSTANCE = new GodStrengthPower();

    private GodStrengthPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/god_strength"));
    }

    @Override
    public Text name() {
        return Text.literal("God Strength");
    }

    @Override
    public boolean seenThroughDomains() {
        return false;
    }
}
