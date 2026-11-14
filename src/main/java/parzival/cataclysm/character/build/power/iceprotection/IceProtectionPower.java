package parzival.cataclysm.character.build.power.iceprotection;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.power.Power;

/** Ice protection: immune to freezing ({@link IceProtection}, which the characters that have it still switch on themselves). */
public final class IceProtectionPower extends Power {

    public static final IceProtectionPower INSTANCE = new IceProtectionPower();

    private IceProtectionPower() {
        super(new Identifier(Cataclysm.MOD_ID, "power/ice_protection"));
    }

    @Override
    public Text name() {
        return Text.literal("Ice Protection");
    }
}
