package parzival.cataclysm.character.build.power.pocketspace;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Pocket space: hidden slots for real weapons, pulled to hand and sent back. Not built yet. */
public final class PocketSpacePower extends Power {

    public static final PocketSpacePower INSTANCE = new PocketSpacePower();

    private PocketSpacePower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/pocket_space"));
    }

    @Override
    public Text name() {
        return Text.literal("Pocket Space");
    }
}
