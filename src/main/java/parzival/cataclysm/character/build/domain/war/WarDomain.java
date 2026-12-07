package parzival.cataclysm.character.build.domain.war;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/**
 * War, an overlay domain. No perks yet.
 *
 * <p>Was the war god's (2026-12-06): a domain is shared by everyone who has it and is not a title, and Grand, who has
 * this one, is a hero and not a god. In the lore it woke up in him on its own, from the essence of Mhór's old body,
 * shaped by who he is.</p>
 */
public final class WarDomain extends Domain {

    public static final WarDomain INSTANCE = new WarDomain();

    private WarDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/war"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("War");
    }
}
