package parzival.cataclysm.character.power;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * The wire for hotbar-slot powers.
 *
 * <h2>The C2S packet carries a button and nothing else</h2>
 * <p>Not the slot, not the power, not the form — one byte saying which of the two keys was pressed.
 * Everything else the server works out for itself: the selected slot off its own inventory copy,
 * the power off {@link PowerSlots}, the character off the equipped book. A client can therefore ask
 * for "primary" and only ever get the primary of a power it genuinely has, on the slot it genuinely
 * has selected. An id on the wire is an id somebody can forge.</p>
 *
 * <p>Not tracked data, for the reason spelled out at length in {@code MorphNetworking} — positional
 * entity-data ids only agree when both sides load the same mods, and this client and server do
 * not.</p>
 */
public final class PowerNetworking {

    /** C2S: "I pressed a power key." One byte: {@link #BUTTON_PRIMARY} or {@link #BUTTON_SECONDARY}. */
    public static final Identifier POWER_USE = Cataclysm.id("power_use");

    /**
     * S2C: "open this menu." An {@link Identifier} naming the menu, followed by whatever that menu's
     * power chose to send with it.
     *
     * <p>The server opens menus rather than the client opening them by itself, so the "do I actually
     * have this power" question is answered in exactly one place. The client could of course draw a
     * screen on its own — it is a client — but nothing that screen sends is trusted, so doing so
     * buys a picture of a menu and no ability whatsoever.</p>
     */
    public static final Identifier POWER_MENU = Cataclysm.id("power_menu");

    public static final byte BUTTON_PRIMARY = 0;
    public static final byte BUTTON_SECONDARY = 1;

    private PowerNetworking() {}

    public static void registerServerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(POWER_USE, (server, player, handler, buf, responseSender) -> {
            // Read on the network thread: the buffer is released once this returns, so deferring the
            // read into server.execute would be reading freed memory.
            byte button = buf.readByte();

            // How long the key was held. Client-measured and therefore a request rather than a fact;
            // whoever acts on it clamps it. See MorphTransition#ofHeld.
            int heldTicks = buf.readVarInt();

            server.execute(() -> PowerSlots.resolve(player).ifPresent(power -> {
                switch (button) {
                    case BUTTON_PRIMARY -> power.onPrimary(player, heldTicks);
                    case BUTTON_SECONDARY -> power.onSecondary(player);
                    default -> { }
                }
            }));
        });
    }

    /** Tells one player's client to open a power's menu, with an optional payload for that menu. */
    public static void openMenu(ServerPlayerEntity player, Identifier menu, Consumer<PacketByteBuf> payload) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeIdentifier(menu);
        payload.accept(buf);
        ServerPlayNetworking.send(player, POWER_MENU, buf);
    }
}
