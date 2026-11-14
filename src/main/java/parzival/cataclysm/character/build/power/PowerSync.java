package parzival.cataclysm.character.build.power;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Tells each client which of their hotbar slots drive which spell.
 *
 * <h2>Why the client has to be told at all</h2>
 * <p>Spell Engine builds its spell hotbar client-side, from the container on the <b>held item</b>
 * ({@code SpellHotbar.update} → {@code SpellContainerHelper.getEquipped}). To fill it from the
 * selected <em>slot</em> instead, the client has to know what that slot carries — and it cannot
 * work that out for itself, because ownership depends on the assigned spell book, which is checked
 * with server-side state ({@code CharacterSelectionManager} plus the book's owner stamp). Rather
 * than reimplement that check client-side and let two copies drift, the server does the one it
 * already trusts and sends the answer.</p>
 *
 * <h2>Sent on change, not on a timer</h2>
 * <p>Recomputed once a second and sent only when it differs from what that player was last told, so
 * a character switch, losing the book or gaining a power all propagate within a second while a
 * player standing still costs one map comparison. The alternative — pushing from every place that
 * could change it — means finding all of them, and this pack has already been bitten by a
 * "somebody forgot to update the other copy" bug.</p>
 *
 * <p>Deliberately not tracked data, for the reason set out in {@code MorphNetworking}: positional
 * entity-data ids only agree when both sides load the same mods, and these do not.</p>
 */
public final class PowerSync {

    /** S2C: {@code slot -> spell id} for the receiving player, then their icon colour. */
    public static final Identifier POWER_SLOTS = Cataclysm.id("power_slots");

    private static final int RESYNC_INTERVAL_TICKS = 20;

    /** Everything one packet says, compared whole so a colour change alone still gets sent. */
    private record Sent(Map<Integer, Identifier> slots, int colour) {}

    private static final Map<UUID, Sent> LAST_SENT = new HashMap<>();

    private PowerSync() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % RESYNC_INTERVAL_TICKS != 0) return;

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                sync(player);
            }
        });

        // Dropped on disconnect so a rejoining player is re-told rather than being assumed to
        // still know — their client cache was cleared when the connection closed.
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> LAST_SENT.remove(handler.getPlayer().getUuid()));
    }

    /** Recomputes this player's slots and sends them if anything changed. */
    public static void sync(ServerPlayerEntity player) {
        Map<Integer, Identifier> slots = PowerSlots.spellSlotsFor(player);
        // No powers, no colour: a character whose book is off should not leave a tint behind.
        int colour = slots.isEmpty() ? PowerSlots.NO_COLOUR : PowerSlots.colourFor(player);
        Sent current = new Sent(slots, colour);

        // equals() against a null previous is false, so a player who has never been told anything
        // gets one packet even when the answer is "no powers" — which the client needs, or a stale
        // cache from a previous character would survive the switch.
        if (current.equals(LAST_SENT.get(player.getUuid()))) return;

        LAST_SENT.put(player.getUuid(), current);

        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(slots.size());
        slots.forEach((slot, spellId) -> {
            buf.writeByte(slot);
            buf.writeIdentifier(spellId);
        });
        buf.writeInt(colour);

        ServerPlayNetworking.send(player, POWER_SLOTS, buf);
    }
}
