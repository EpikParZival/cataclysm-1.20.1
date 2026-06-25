package parzival.cataclysm.character.type.rafiu.pillager_plus;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Strips the Pillager Plus glint from any book held by a player other than Rafiu.
 *
 * <p>{@link PillagerPlusRegistry#updateFromBook} only ever sees books reachable by
 * Rafiu, so a copy that has been dropped or handed to someone else needs a separate
 * pass to go dull. This ticker walks every online player's main inventory each
 * server tick and strips the glint from any Pillager Plus book found there.</p>
 *
 * <p>Lives inside the {@code pillager_plus} package per the package-isolation rule;
 * nothing outside this package needs to know it exists.</p>
 */
public final class PillagerPlusGlintTicking {

    private static boolean registered = false;

    private PillagerPlusGlintTicking() {}

    /** Call once during mod setup. Safe to call multiple times. */
    public static void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.START_SERVER_TICK.register(PillagerPlusGlintTicking::tickAllPlayers);
    }

    private static void tickAllPlayers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            for (int i = 0; i < player.getInventory().size(); i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (PillagerPlusRegistry.stripGlintIfPillagerPlusBook(stack)) {
                    player.getInventory().markDirty();
                }
            }
        }
    }
}
