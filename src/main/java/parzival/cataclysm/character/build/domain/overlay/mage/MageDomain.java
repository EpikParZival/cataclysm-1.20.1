package parzival.cataclysm.character.build.domain.overlay.mage;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/**
 * The mage, an overlay domain.
 *
 * <p>Its perk is done by {@link MagicProtection}, beside it, which the characters that have it still switch on
 * themselves, as before.</p>
 */
public final class MageDomain extends Domain {

    public static final Perk MAGIC_PROTECTION = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/magic_protection"),
            Text.literal("Magic Protection"),
            Text.literal("Immune to magic damage"),
            Perk.Kind.PHYSICAL);

    private static final List<Perk> PERKS = List.of(MAGIC_PROTECTION);

    public static final MageDomain INSTANCE = new MageDomain();

    private MageDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/mage"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Mage");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
