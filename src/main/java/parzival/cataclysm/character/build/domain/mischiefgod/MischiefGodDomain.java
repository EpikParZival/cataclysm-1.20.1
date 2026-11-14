package parzival.cataclysm.character.build.domain.mischiefgod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;

import java.util.List;

/** The god of mischief, an overlay domain. */
public final class MischiefGodDomain extends Domain {

    public static final Perk WIT = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/wit"),
            Text.literal("Wit"),
            Text.literal("Quick and sharp-tongued"),
            Perk.Kind.MENTAL);

    public static final Perk INTELLECT = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/intellect"),
            Text.literal("Intellect"),
            Text.literal("Thinks several steps ahead"),
            Perk.Kind.MENTAL);

    public static final Perk LANGUAGES = new Perk(
            new Identifier(Cataclysm.MOD_ID, "perk/languages"),
            Text.literal("Languages"),
            Text.literal("Understands any language and can grant one to others"),
            Perk.Kind.MENTAL);

    private static final List<Perk> PERKS = List.of(WIT, INTELLECT, LANGUAGES);

    public static final MischiefGodDomain INSTANCE = new MischiefGodDomain();

    private MischiefGodDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/mischief_god"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Mischief God");
    }

    @Override
    public List<Perk> perks() {
        return PERKS;
    }
}
