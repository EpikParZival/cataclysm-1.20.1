package parzival.cataclysm.character.build.domain.base.piglin;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/**
 * Piglin, a base domain (a species).
 *
 * <p>Its perks are done by {@link PiglinAura} and {@link LavaFireImmunity}, beside it, which the characters that
 * have them still switch on themselves, as before.</p>
 */
public final class PiglinDomain extends Domain {

    public static final Perk PIGLIN_AURA = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/piglin_aura"),
            Text.literal("Piglin Aura"),
            Text.literal("Nether mobs and the undead, all but the Wither, refuse to fight"),
            Perk.Kind.PHYSICAL);

    public static final Perk LAVA_FIRE_IMMUNITY = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/lava_fire_immunity"),
            Text.literal("Lava and Fire Immunity"),
            Text.literal("Fire and lava do no harm, and never set alight"),
            Perk.Kind.PHYSICAL);

    private static final List<Perk> PERKS = List.of(PIGLIN_AURA, LAVA_FIRE_IMMUNITY);

    public static final PiglinDomain INSTANCE = new PiglinDomain();

    private PiglinDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/piglin"), Layer.BASE);
    }

    @Override
    public Text name() {
        return Text.literal("Piglin");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
