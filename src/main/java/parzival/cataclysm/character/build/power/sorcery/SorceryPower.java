package parzival.cataclysm.character.build.power.sorcery;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.Power;

import java.util.List;

/** Sorcery as a power of a character's build: the hotbar power {@link Sorcery}. */
public final class SorceryPower extends Power {

    public static final SorceryPower INSTANCE = new SorceryPower();

    private SorceryPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/sorcery"));
    }

    @Override
    public Text name() {
        return Text.literal("Sorcery");
    }

    @Override
    public List<CharacterPower> hotbarActions() {
        return List.of(Sorcery.INSTANCE);
    }
}
