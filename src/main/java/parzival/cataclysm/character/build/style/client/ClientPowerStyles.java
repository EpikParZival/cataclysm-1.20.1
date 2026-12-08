package parzival.cataclysm.character.build.style.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.CharacterBuild;
import parzival.cataclysm.character.build.CharacterBuilds;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.power.Power;
import parzival.cataclysm.character.build.style.PowerStyle;
import parzival.cataclysm.character.build.style.PowerStyleSync;
import parzival.cataclysm.character.build.style.PowerStyles;

/**
 * The client's copy of whose style is whose, worked out from what the server tells it ({@link PowerStyleSync}) the way
 * the server does ({@link PowerStyles#resolve}): what every power's visuals ask before drawing someone's power.
 * {@code ClientPowerStyles.of(SorceryPower.INSTANCE, entityId).sigils()}. Anybody it was not told about is plain.
 */
public final class ClientPowerStyles {

    /** Someone's style, for powers seen through domains and for those that are not; worked out once, as it comes. */
    private record Styles(PowerStyle throughDomains, PowerStyle own) {
    }

    private static final Map<Integer, Styles> STYLES = new HashMap<>();

    private ClientPowerStyles() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PowerStyleSync.POWER_STYLE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            String character = buf.readBoolean() ? buf.readString() : null;
            Identifier domain = buf.readBoolean() ? buf.readIdentifier() : null;
            client.execute(() -> {
                if (character == null && domain == null) {
                    STYLES.remove(id);
                    return;
                }
                CharacterBuild build = character == null ? null : CharacterBuilds.get(character).orElse(null);
                Domain styled = domain == null ? null : PowerStyles.domainById(domain).orElse(null);
                STYLES.put(id, new Styles(PowerStyles.resolve(build, styled, true), PowerStyles.resolve(build, null, false)));
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STYLES.clear());
    }

    /** The style of the entity {@code entityId}. */
    public static PowerStyle of(int entityId) {
        Styles styles = STYLES.get(entityId);
        return styles == null ? PowerStyle.PLAIN : styles.throughDomains();
    }

    /** The style of the entity {@code entityId} as {@code power} has it. */
    public static PowerStyle of(Power power, int entityId) {
        Styles styles = STYLES.get(entityId);
        if (styles == null) return PowerStyle.PLAIN;
        return power.seenThroughDomains() ? styles.throughDomains() : styles.own();
    }

    public static PowerStyle of(Power power, @Nullable Entity entity) {
        return entity == null ? PowerStyle.PLAIN : of(power, entity.getId());
    }
}
