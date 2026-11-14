package parzival.cataclysm.character.build.power.morphing;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.Power;

import java.util.List;

/** Morphing as a power of a character's build: the hotbar power {@link ShapeshiftAbility}. */
public final class MorphingPower extends Power {

    public static final MorphingPower INSTANCE = new MorphingPower();

    private MorphingPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/morphing"));
    }

    @Override
    public Text name() {
        return Text.literal("Morphing");
    }

    @Override
    public List<CharacterPower> hotbarActions() {
        return List.of(ShapeshiftAbility.INSTANCE);
    }
}
