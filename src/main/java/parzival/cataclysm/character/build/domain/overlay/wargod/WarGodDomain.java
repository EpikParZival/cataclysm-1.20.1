package parzival.cataclysm.character.build.domain.overlay.wargod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/**
 * The War God, an overlay domain. No perks yet.
 *
 * <p>A domain is shared by everyone who has it and does not make whoever has it a god: Grand has this one and is a
 * hero ({@code GreekHeroDomain}, on top of it). In the lore it woke up in him on its own, from the essence of Mhór's
 * old body, shaped by who he is.</p>
 */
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
