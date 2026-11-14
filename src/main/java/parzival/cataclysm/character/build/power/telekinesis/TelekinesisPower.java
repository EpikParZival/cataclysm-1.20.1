package parzival.cataclysm.character.build.power.telekinesis;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.Power;

import java.util.List;

/** Telekinesis as a power of a character's build: the hotbar power {@link Telekinesis}. */
public final class TelekinesisPower extends Power {

    public static final TelekinesisPower INSTANCE = new TelekinesisPower();

    private TelekinesisPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/telekinesis"));
    }

    @Override
    public Text name() {
        return Text.literal("Telekinesis");
    }

    @Override
    public List<CharacterPower> hotbarActions() {
        return List.of(Telekinesis.INSTANCE);
    }
}
