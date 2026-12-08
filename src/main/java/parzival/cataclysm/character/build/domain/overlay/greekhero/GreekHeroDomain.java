package parzival.cataclysm.character.build.domain.overlay.greekhero;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/**
 * The Greek hero, an overlay domain. No perks yet.
 *
 * <p>In the Greek myths a hero (hemitheos) can carry a god's powers without being a god; only the gods can make a
 * mortal a god, and almost always it is Zeus who does (Heracles). Grand has the War God's powers
 * ({@code WarGodDomain}, under this one), from the essence in Mhór's old body, but is a hero.</p>
 */
public final class GreekHeroDomain extends Domain {

    public static final GreekHeroDomain INSTANCE = new GreekHeroDomain();

    private GreekHeroDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/greek_hero"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Greek Hero");
    }
}
