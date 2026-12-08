package parzival.cataclysm.character.build.domain;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.LivingEntity;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.cursedphoenix.CursedPhoenixDomain;
import parzival.cataclysm.index.CataclysmEffects;

/**
 * The domains someone has right now, in lens order: their character's base, then each overlay as it was added
 * ({@code CharacterBuild.domainsInLensOrder}), then any a status effect lays over them: the Cursed Phoenix, while its
 * effect lasts ("a domain, but can only be applied to characters via the status effect"). Server side: who plays which
 * character is the server's to know.
 */
public final class ActiveDomains {

    /** The domains no character is built with, that only an effect gives. */
    public static final List<Domain> EXTRA = List.of(CursedPhoenixDomain.INSTANCE);

    private ActiveDomains() {
    }

    public static List<Domain> of(LivingEntity entity) {
        List<Domain> domains = new ArrayList<>();
        // The character whose book they wear (2026-12-08: "All characters should follow the book").
        parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(entity)
                .flatMap(CharacterBuilds::get)
                .ifPresent(build -> domains.addAll(build.domainsInLensOrder()));
        if (entity.hasStatusEffect(CataclysmEffects.CURSED_PHOENIX)) {
            domains.remove(CursedPhoenixDomain.INSTANCE);
            domains.add(CursedPhoenixDomain.INSTANCE);
        }
        return domains;
    }
}
