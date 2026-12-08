package parzival.cataclysm.character.build.domain.overlay.wither;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/**
 * The wither, an overlay domain.
 *
 * <p>Its perks are done by {@link WitherImmunity} and {@link NetherBuffs}, beside it, which the characters that
 * have them still switch on themselves, as before.</p>
 */
public final class WitherDomain extends Domain {

    public static final Perk WITHER_IMMUNITY = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/wither_immunity"),
            Text.literal("Wither Immunity"),
            Text.literal("The Wither effect never takes hold"),
            Perk.Kind.PHYSICAL);

    public static final Perk NETHER_BUFFS = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/nether_buffs"),
            Text.literal("Nether Buffs"),
            Text.literal("Stronger, tougher and healing in the Nether"),
            Perk.Kind.PHYSICAL);

    private static final List<Perk> PERKS = List.of(WITHER_IMMUNITY, NETHER_BUFFS);

    public static final WitherDomain INSTANCE = new WitherDomain();

    private WitherDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/wither"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Wither");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
