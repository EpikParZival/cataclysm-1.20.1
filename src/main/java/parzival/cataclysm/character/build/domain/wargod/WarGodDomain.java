package parzival.cataclysm.character.build.domain.wargod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/** The god of war, an overlay domain. No perks yet. */
public final class WarGodDomain extends Domain {

    public static final WarGodDomain INSTANCE = new WarGodDomain();

    private WarGodDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/war_god"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("War God");
    }
}
