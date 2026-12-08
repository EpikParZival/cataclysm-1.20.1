package parzival.cataclysm.character.build.power.illagerrts;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.build.power.illagerrts.ability.PillagerAura;
import parzival.cataclysm.character.build.power.illagerrts.ability.RavagerRiding;
import parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusGlintTicking;
import parzival.cataclysm.character.build.power.illagerrts.pillager_plus.PillagerPlusRegistry;
import parzival.cataclysm.character.build.power.illagerrts.raid.BeastTamer;
import parzival.cataclysm.character.build.power.illagerrts.raid.Duskbinder;
import parzival.cataclysm.character.build.power.illagerrts.raid.IllusionerCaptain;
import parzival.cataclysm.character.build.power.illagerrts.raid.RaidCaptains;
import parzival.cataclysm.character.build.power.illagerrts.raid.SeekHornRaid;
import parzival.cataclysm.character.build.power.illagerrts.raid.WardTotemEntity;
import parzival.cataclysm.character.build.power.illagerrts.rts.RtsEngine;

/**
 * Starts everything the Illager RTS power ({@link IllagerRtsPower}) is made of, and runs its per-player parts. Moved
 * here from Rafiu's {@code IllagerCharacter} (2026-12-08), which now only says what the Illager is built from.
 *
 * <p>This class owns the single predicate that drives {@link PillagerAura}: <b>protected</b>, the player wearing the
 * Illager book <em>or</em> any current Pillager Plus member. Every aura effect (damage blocking, mob pacification,
 * Golem aggro, villager fear, trade penalties) targets this group. {@link PillagerAura} never imports anything from
 * {@code pillager_plus}; it only gets the predicate given here.</p>
 */
public final class IllagerRts {

    private static boolean registered;

    private IllagerRts() {
    }

    /** Once, at start-up: from {@code IllagerCharacter.register}. */
    public static void register() {
        if (registered) return;
        registered = true;
        IllagerSounds.register();
        RtsEngine.register();
        SeekHornRaid.register();
        RavagerRiding.register();
        BeastTamer.register();
        Duskbinder.init();
        WardTotemEntity.register();
        RaidCaptains.register();
        IllusionerCaptain.register();
        PillagerAura.register(IllagerRts::isProtected);
        PillagerPlusGlintTicking.register(IllagerRts::isAuraOwner);
    }

    /** Every tick the Illager book is worn. */
    public static void tick(ServerPlayerEntity player) {
        // Keeps Pillager Plus membership up to date from the book being carried. tickFromBook rate-limits the scan
        // itself, and does nothing without the book, so this is always safe.
        PillagerPlusRegistry.tickFromBook(player);
    }

    /** When the player wearing the Illager book uses an entity. */
    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
        PillagerAura.onUseEntity(player, entity);
    }

    /** Only the player wearing the Illager book. */
    private static boolean isAuraOwner(ServerPlayerEntity player) {
        return IllagerBook.isWearing(player);
    }

    /**
     * Anyone the Pillager Plus system protects: the player wearing the Illager book, or any character listed in the
     * Pillager Plus book. Used for damage blocking and mob pacification.
     */
    private static boolean isProtected(ServerPlayerEntity player) {
        return isAuraOwner(player) || PillagerPlusRegistry.hasPillagerPlus(player);
    }
}
