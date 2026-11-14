package parzival.cataclysm.character.build.power.client;

import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import parzival.cataclysm.character.CharacterSpellBookAssigner;
import parzival.cataclysm.character.CharacterSpellBookRegistry;
import parzival.cataclysm.character.build.power.CharacterPower;
import parzival.cataclysm.character.build.power.PowerSlots;

/**
 * What a character's book is for, written on the book.
 *
 * <h2>Why this has to be written by hand</h2>
 * <p>Spell Engine lists the spells in an item's {@code SpellContainer}, which is the right answer
 * for a spell book somebody has learned spells into and the wrong one here. A character's powers are
 * <b>not</b> on the book: they sit on a hotbar slot ({@link PowerSlots}), and putting them on the
 * book instead was tried and reverted — see {@code ShapeshiftAbility.removeFromBook}, where a spell
 * on the book leaked onto every sword through a proxy container. So the container is legitimately
 * empty, Spell Engine legitimately draws nothing, and the player is legitimately confused: the one
 * object that represents their character says nothing about what it does.</p>
 *
 * <p>Hence a tooltip that is told rather than derived. It reads the book's own stamped key and asks
 * {@link PowerSlots} what that character has, so it cannot drift from what the keys actually fire —
 * a power added to a character appears here with no further work, and a power removed disappears.
 * Nothing about it is a claim of ownership: it describes the book, and the gate that decides whether
 * you may <em>use</em> any of it is still {@code hasEquippedAssignedBook} on the server.</p>
 */
public final class CharacterBookTooltip {

    private CharacterBookTooltip() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, lines) -> {
            String bookKey = CharacterSpellBookAssigner.bookKeyOf(stack);
            if (bookKey == null) return;

            List<CharacterPower> powers = PowerSlots.forBook(bookKey);
            if (powers.isEmpty()) return;

            // The character's own name, so a book found in a chest says whose it is. The display
            // name rather than the key — the key is an internal spelling and this is for reading.
            lines.add(Text.empty());
            lines.add(Text.literal(CharacterSpellBookRegistry.displayName(bookKey))
                    .formatted(Formatting.GOLD));

            for (CharacterPower power : powers) {
                lines.add(Text.literal(" ")
                        .append(power.name().copy().formatted(Formatting.LIGHT_PURPLE)));
            }
        });
    }
}
