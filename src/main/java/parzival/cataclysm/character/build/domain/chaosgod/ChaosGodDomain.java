package parzival.cataclysm.character.build.domain.chaosgod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/** The god of chaos, an overlay domain. No perks yet. */
public final class ChaosGodDomain extends Domain {

    public static final ChaosGodDomain INSTANCE = new ChaosGodDomain();

    private ChaosGodDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/chaos_god"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Chaos God");
    }
}
