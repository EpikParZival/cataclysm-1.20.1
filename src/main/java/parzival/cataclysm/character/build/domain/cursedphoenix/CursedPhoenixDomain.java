package parzival.cataclysm.character.build.domain.cursedphoenix;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/**
 * The cursed phoenix, an overlay domain: what the Cursed Phoenix status effect makes of whoever has it.
 *
 * <p>The effect stays a status effect ({@code cataclysm:cursed_phoenix}, {@code effect/CursedPhoenixEffect}),
 * with its Maligold Scythe in {@code item/}; this only names the domain. No perks yet.</p>
 */
public final class CursedPhoenixDomain extends Domain {

    public static final CursedPhoenixDomain INSTANCE = new CursedPhoenixDomain();

    private CursedPhoenixDomain() {
        super(new Identifier(Cataclysm.MOD_ID, "domain/cursed_phoenix"), Layer.OVERLAY);
    }

    @Override
    public Text name() {
        return Text.literal("Cursed Phoenix");
    }
}
