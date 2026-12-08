package parzival.cataclysm.character.build.style;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.CharacterSelectionManager;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.ActiveDomains;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.power.Power;

/**
 * Whose style is whose ({@link PowerStyle}).
 *
 * <h2>Which style someone has</h2>
 * <ol>
 *   <li><b>Their domains'</b>: their domains, outermost first ({@link ActiveDomains}: the Cursed Phoenix while its
 *       effect lasts, then the overlays newest first, then the base), the first that gives a style
 *       ({@code Domain.style}), whole. So an overlay's covers the base's, and losing the overlay falls back to what is
 *       underneath. None: plain.</li>
 *   <li><b>Their character's own</b>, if their build gives one: {@code style} combines with the domains' (each trait
 *       it sets is the character's, the rest the domains': {@link PowerStyle#over}); {@code styleInstead} overshadows
 *       them (the character's alone, what it leaves unset plain).</li>
 * </ol>
 * <p>A power not seen through domains ({@link Power#seenThroughDomains}, God Strength) has the character's own alone,
 * over plain.</p>
 *
 * <p>Decided on the server, from who is playing whom; each client is told whose character and which domain someone's
 * style comes from ({@link PowerStyleSync}) and works out the same ({@code ClientPowerStyles}).</p>
 */
public final class PowerStyles {

    private static final Map<Identifier, Domain> BY_ID = new HashMap<>();

    private PowerStyles() {
    }

    /** {@code entity}'s style. Server side. */
    public static PowerStyle of(LivingEntity entity) {
        return resolve(build(entity), domain(entity), true);
    }

    /** {@code entity}'s style as {@code power} has it. Server side. */
    public static PowerStyle of(Power power, LivingEntity entity) {
        return power.seenThroughDomains() ? of(entity) : resolve(build(entity), null, false);
    }

    /**
     * The style of someone whose character's build is {@code build} and whose styled domain is {@code domain}, either
     * of them null for none; {@code throughDomains} false for a power not seen through domains. The same on both sides.
     */
    public static PowerStyle resolve(@Nullable CharacterBuild build, @Nullable Domain domain, boolean throughDomains) {
        PowerStyle domains = throughDomains ? styleOf(domain) : PowerStyle.PLAIN;
        PowerStyle own = build == null ? null : build.style();
        if (own == null) return domains;
        return build.styleInstead() ? own : own.over(domains);
    }

    /** The domain whose style {@code entity} has, or null for none. Server side. */
    @Nullable
    public static Domain domain(LivingEntity entity) {
        List<Domain> domains = ActiveDomains.of(entity);
        for (int i = domains.size() - 1; i >= 0; i--) {
            if (domains.get(i).style() != null) return domains.get(i);
        }
        return null;
    }

    /** The book key of {@code entity}'s character, if their build gives a style of its own; else null. Server side. */
    @Nullable
    public static String character(LivingEntity entity) {
        String key = parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(entity).orElse(null);
        if (key == null) return null;
        CharacterBuild build = CharacterBuilds.get(key).orElse(null);
        return build != null && build.style() != null ? key : null;
    }

    /** {@code domain}'s style; plain for none. */
    public static PowerStyle styleOf(@Nullable Domain domain) {
        PowerStyle style = domain == null ? null : domain.style();
        return style != null ? style : PowerStyle.PLAIN;
    }

    /** The domain with this id, from every character's build and the domains only an effect gives. */
    public static synchronized Optional<Domain> domainById(Identifier id) {
        Domain domain = BY_ID.get(id);
        if (domain == null) {
            for (CharacterBuild build : CharacterBuilds.all().values()) {
                for (Domain each : build.domainsInLensOrder()) BY_ID.put(each.id(), each);
            }
            for (Domain each : ActiveDomains.EXTRA) BY_ID.put(each.id(), each);
            domain = BY_ID.get(id);
        }
        return Optional.ofNullable(domain);
    }

    @Nullable
    private static CharacterBuild build(LivingEntity entity) {
        return parzival.cataclysm.character.CharacterSpellBookAssigner.characterOf(entity).flatMap(CharacterBuilds::get).orElse(null);
    }
}
