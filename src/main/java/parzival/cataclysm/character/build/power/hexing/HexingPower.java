package parzival.cataclysm.character.build.power.hexing;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Hexing: putting misfortune on a target. Not built yet. */
public final class HexingPower extends Power {

    public static final HexingPower INSTANCE = new HexingPower();

    private HexingPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/hexing"));
    }

    @Override
    public Text name() {
        return Text.literal("Hexing");
    }
}
