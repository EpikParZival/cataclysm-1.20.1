package parzival.cataclysm.character.build.power.teleportation;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Teleportation: moving instantly, including swapping places with a player or mob. Not built yet. */
public final class TeleportationPower extends Power {

    public static final TeleportationPower INSTANCE = new TeleportationPower();

    private TeleportationPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/teleportation"));
    }

    @Override
    public Text name() {
        return Text.literal("Teleportation");
    }
}
