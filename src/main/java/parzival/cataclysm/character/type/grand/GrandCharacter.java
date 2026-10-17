package parzival.cataclysm.character.type.grand;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.power.PowerSlots;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.type.grand.ability.CancerAttack;
import parzival.cataclysm.character.type.grand.war_god.scorched_earth.ScorchedEarth;
import parzival.cataclysm.character.type.grand.ability.SwiftSwimming;

/**
 * Entry point for Grand — the WarGod.
 *
 * <p>Carries the shared {@link GodAbility} set (hidden Resistance I + Strength I,
 * half magic damage, kinetic death protection), swims far faster than normal
 * (see {@link SwiftSwimming}), and suffers random cancer attacks
 * (see {@link CancerAttack}).</p>
 */
public final class GrandCharacter {

    public static final String BOOK_KEY = "grand";

    private GrandCharacter() {
    }

    public static void register() {
        // On a hotbar slot, like Parzival's shapeshift. The spell id it declares is what puts the
        // icon and the cast bar on Spell Engine's hotbar; PowerSpellCasting fires it on release.
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ScorchedEarth.INSTANCE);
        GodAbility.register(GrandCharacter::isOwner);
        CancerAttack.register();  // cancels cosmetic Wither's damage so deaths read as cancer

        // Spell Engine drives the trigger and the charge; this only listens for the
        // release. Nothing to tick — see the class javadoc.
        ScorchedEarth.register();
    }

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
        SwiftSwimming.applyTo(player);
        CancerAttack.applyTo(player);

        // Writes the ultimate into the book's NBT if absent — see the method's javadoc for
        // why a spell_assignments file cannot do this. No-ops once the spell is present.
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}
