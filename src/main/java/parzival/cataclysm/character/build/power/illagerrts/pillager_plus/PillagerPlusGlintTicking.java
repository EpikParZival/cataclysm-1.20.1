package parzival.cataclysm.character.build.power.illagerrts.pillager_plus;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.function.Predicate;

/**
 * Strips the Pillager Plus glint from any book held by a player other than Rafiu.
 *
 * <p>{@link PillagerPlusRegistry#updateFromBook} only ever sees books reachable by
 * Rafiu, so a copy that has been dropped or handed to someone else needs a separate
 * pass to go dull. This ticker walks online players' main inventories and strips the
 * glint from any Pillager Plus book found there.</p>
 *
 * <p><b>Rafiu herself is skipped.</b> Her reachable copies are owned by
 * {@link PillagerPlusRegistry#updateFromBook}, which glints them; stripping them here
 * too would mean the two systems fight over the same stacks every scan and the glint
 * visibly flickers.</p>
 *
 * <p>Lives inside the {@code pillager_plus} package per the package-isolation rule;
 * nothing outside this package needs to know it exists. Like {@code PillagerAura}, it
 * learns who Rafiu is from an injected predicate rather than importing her class.</p>
 */
public final class PillagerPlusGlintTicking {

    /**
     * How often a given player's inventory is re-checked, in ticks. Going dull is
     * cosmetic and not time-critical, so a per-tick sweep of every player's 41 slots
     * was pure overhead that scaled with the player count.
     */
    private static final int SCAN_INTERVAL_TICKS = 20;

    private static Predicate<ServerPlayerEntity> auraOwnerCheck = player -> false;

    private static boolean registered = false;

    private PillagerPlusGlintTicking() {}

    /**
     * Call once during mod setup. Safe to call multiple times.
     *
     * @param auraOwnerCheck returns true for Rafiu herself, whose books this ticker
     *                       must leave alone
     */
    public static void register(Predicate<ServerPlayerEntity> auraOwnerCheck) {
        PillagerPlusGlintTicking.auraOwnerCheck = auraOwnerCheck;

        if (registered) return;
        registered = true;
        ServerTickEvents.START_SERVER_TICK.register(PillagerPlusGlintTicking::tickAllPlayers);
    }

    private static void tickAllPlayers(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            // Players tick with independent ages, so this spreads the sweep across
            // ticks instead of doing every player on the same one.
            if (player.age % SCAN_INTERVAL_TICKS != 0) continue;
            if (auraOwnerCheck.test(player)) continue;

            for (int i = 0; i < player.getInventory().size(); i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (PillagerPlusRegistry.stripGlintIfPillagerPlusBook(stack)) {
                    player.getInventory().markDirty();
                }
            }
        }
    }
}
