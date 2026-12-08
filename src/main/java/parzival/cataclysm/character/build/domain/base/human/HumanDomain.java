package parzival.cataclysm.character.build.domain.base.human;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/** Human, a base domain (a species). No perks yet. */
public final class HumanDomain extends Domain {

    public static final HumanDomain INSTANCE = new HumanDomain();

    private HumanDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/human"), Layer.BASE);
    }

    @Override
    public Text name() {
        return Text.literal("Human");
    }
}
