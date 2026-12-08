package parzival.cataclysm.character.build.style;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.Cataclysm;
import parzival.cataclysm.character.build.domain.Domain;

/**
 * Tells every client where each player's style comes from ({@link PowerStyles}): their character, if their build gives
 * one of its own, and the domain whose style they have, if any. Each client works out the style itself from those, so
 * what they draw of someone's powers is drawn in that someone's style.
 *
 * <p>As {@code PowerSync}: worked out every half second, sent only when it changed, to the player and everyone tracking
 * them; and to anyone who starts tracking them, so a client that was away when it changed is not left with the old one.
 * Neither: plain.</p>
 */
public final class PowerStyleSync {

    /** S2C: an entity id; whether a character's own style counts, and if so its book key; whether a domain's, and its id. */
    public static final Identifier POWER_STYLE = Cataclysm.id("power_style");

    private static final int RESYNC_INTERVAL_TICKS = 10;

    /** Where a style comes from: either may be null. */
    private record From(@Nullable String character, @Nullable Identifier domain) {
        static final From NOWHERE = new From(null, null);
    }

    private static final Map<UUID, From> LAST_SENT = new HashMap<>();

    private PowerStyleSync() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % RESYNC_INTERVAL_TICKS != 0) return;
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) sync(player);
        });
        EntityTrackingEvents.START_TRACKING.register((tracked, viewer) -> {
            if (tracked instanceof ServerPlayerEntity player) {
                send(viewer, player.getId(), LAST_SENT.getOrDefault(player.getUuid(), From.NOWHERE));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_SENT.remove(handler.getPlayer().getUuid()));
    }

    /** Works out where {@code player}'s style comes from and sends it on if it changed. */
    public static void sync(ServerPlayerEntity player) {
        Domain domain = PowerStyles.domain(player);
        From from = new From(PowerStyles.character(player), domain == null ? null : domain.id());
        if (from.equals(LAST_SENT.get(player.getUuid()))) return;
        LAST_SENT.put(player.getUuid(), from);
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) send(viewer, player.getId(), from);
        }
        send(player, player.getId(), from);
    }

    private static void send(ServerPlayerEntity to, int entityId, From from) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entityId);
        buf.writeBoolean(from.character() != null);
        if (from.character() != null) buf.writeString(from.character());
        buf.writeBoolean(from.domain() != null);
        if (from.domain() != null) buf.writeIdentifier(from.domain());
        ServerPlayNetworking.send(to, POWER_STYLE, buf);
    }
}
