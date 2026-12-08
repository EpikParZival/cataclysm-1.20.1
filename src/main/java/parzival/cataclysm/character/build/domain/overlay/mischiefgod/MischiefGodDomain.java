package parzival.cataclysm.character.build.domain.overlay.mischiefgod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;
import parzival.cataclysm.character.build.power.morphing.config.MorphSwayConfig;
import parzival.cataclysm.character.build.style.PowerStyle;

import java.util.List;

/**
 * The god of mischief, an overlay domain.
 *
 * <p>Its style ({@link #style}): only its transformation, the mischief look, a line curling round the body (Parzival's).
 * The rest of its powers are drawn in their default looks (2026-12-08: "Remove any domain styles for now. Except for
 * parzival's morph transition").</p>
 */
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

    private static final PowerStyle STYLE = PowerStyle.builder()
            .transformation(MorphSwayConfig.MISCHIEF)
            .build();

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

    @Override
    public PowerStyle style() {
        return STYLE;
    }
}
