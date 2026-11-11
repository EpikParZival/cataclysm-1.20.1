package parzival.cataclysm.character.type.parzival;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.ability.GodAbility;
import parzival.cataclysm.character.ability.ShapeshiftAbility;
import parzival.cataclysm.character.power.PowerSlots;
import parzival.cataclysm.character.type.parzival.ability.SwimmingDisablility;

public final class  ParzivalCharacter {
    public static final String BOOK_KEY = "parzival";

    private ParzivalCharacter() {
    }

    public static void register() {
        GodAbility.register(ParzivalCharacter::isOwner);

        // The god of mischief shapeshifts (and Kjenta, with chaos for a transformation). On the last
        // hotbar slot: the two power keys there pick a form and wear it, and the slot stays usable for
        // whatever item is sitting in it. His changes are drawn as mischief (MorphSwayConfig).
        PowerSlots.assign(BOOK_KEY, PowerSlots.LAST_SLOT, ShapeshiftAbility.INSTANCE);
        // Sorcery on the first slot: bolts, the beam, the parry and the bubble. See Sorcery.
        PowerSlots.assign(BOOK_KEY, 0, parzival.cataclysm.character.sorcery.Sorcery.INSTANCE);
        // Telekinesis on the second, beside it and on its chain (2026-10-22). See Telekinesis.
        PowerSlots.assign(BOOK_KEY, 1, parzival.cataclysm.character.telekinesis.Telekinesis.INSTANCE);
        // Mischief is green: the emerald his arm glowed when the lime was put through the charged creeper's
        // swirl, which he liked better than the lime (2026-10-19), so everything of his went that way.
        PowerSlots.colour(BOOK_KEY, 0x62EB69);
    }

    public static void tick(ServerPlayerEntity player) {
        GodAbility.tick(player);
        SwimmingDisablility.applyTo(player);
        // Takes the spell back off the book if an older build wrote it there — leaving it on made
        // any proxy-assigned sword advertise the power. No-ops once clean.
        ShapeshiftAbility.removeFromBook(player);
    }

    public static void onUseEntity(ServerPlayerEntity player, Entity entity) {
    }

    private static boolean isOwner(ServerPlayerEntity player) {
        return CharacterSpellBookAssigner.hasEquippedAssignedBook(player, BOOK_KEY);
    }
}