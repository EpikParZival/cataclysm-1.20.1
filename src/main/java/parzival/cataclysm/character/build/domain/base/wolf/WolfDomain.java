package parzival.cataclysm.character.build.domain.base.wolf;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/** Wolf, a base domain (a species). */
public final class WolfDomain extends Domain {

    public static final Perk INSTINCT = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/instinct"),
            Text.literal("Instinct"),
            Text.literal("Reacts to danger almost before it happens"),
            Perk.Kind.PHYSICAL);

    public static final Perk HEARING = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/hearing"),
            Text.literal("Hearing"),
            Text.literal("Hears far more than most"),
            Perk.Kind.PHYSICAL);

    private static final List<Perk> PERKS = List.of(INSTINCT, HEARING);

    public static final WolfDomain INSTANCE = new WolfDomain();

    private WolfDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/wolf"), Layer.BASE);
    }

    @Override
    public Text name() {
        return Text.literal("Wolf");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
