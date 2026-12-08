package parzival.cataclysm.character.build.domain.overlay.chaosgod;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.style.PowerStyle;

/**
 * The god of chaos, an overlay domain. No perks yet.
 *
 * <p>Its style ({@link #style}): whatever its powers make comes and goes pixel by pixel at random. So Sorcery's bubble
 * forms and breaks up that way, and transformations, one's own and those one causes, are the chaos look.</p>
 */
public final class ChaosGodDomain extends Domain {

    public static final ChaosGodDomain INSTANCE = new ChaosGodDomain();

    private static final PowerStyle STYLE = PowerStyle.builder()
            .formation(PowerStyle.Formation.PIXELS)
            .build();

    private ChaosGodDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/chaos_god"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Chaos God");
    }

    @Override
    public PowerStyle style() {
        return STYLE;
    }
}
