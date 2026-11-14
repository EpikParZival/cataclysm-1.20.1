package parzival.cataclysm.character.build.power.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import parzival.cataclysm.Cataclysm;

/**
 * Client-side map of menu id to the screen that opens for it.
 *
 * <p>{@code PowerNetworking.POWER_MENU} carries an {@link Identifier} and then whatever that menu's
 * power wanted to send with it, so a power that needs a menu adds a {@link Builder} here and writes
 * its own payload server-side. The alternative — one packet per menu — would mean a channel, a
 * receiver and a registration for every power that ever grows a screen.</p>
 */
public final class PowerMenus {

    /**
     * Turns a payload into a screen.
     *
     * <p>Called on the <b>network thread</b>, so an implementation must read the buffer and nothing
     * more; the screen's {@code init()} runs later, on the client thread, which is where any real
     * work belongs.</p>
     */
    @FunctionalInterface
    public interface Builder {
        Screen build(PacketByteBuf payload);
    }

    private static final Map<Identifier, Builder> MENUS = new HashMap<>();

    private PowerMenus() {}

    public static void register(Identifier menu, Builder builder) {
        MENUS.put(menu, builder);
    }

    /** @return the screen to show, or null if this client has no menu registered under that id */
    public static Screen build(Identifier menu, PacketByteBuf payload) {
        Builder builder = MENUS.get(menu);

        if (builder == null) {
            // A server ahead of this client: log it rather than throwing on the network thread,
            // which would drop the connection over a menu.
            Cataclysm.LOGGER.warn("[Power] No menu registered for {}", menu);
            return null;
        }

        return builder.build(payload);
    }
}
