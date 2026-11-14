package parzival.cataclysm.character.build.domain;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Something a {@link Domain} gives whoever has it. Belongs to its domain and is declared there.
 *
 * <p>Separate from {@code Trait}, with its own {@link Kind}: a trait is what a character's own body or mind is like.
 * When two domains give a perk with the same id, the one higher in the stack wins (see {@link Domain}).</p>
 *
 * <p>Descriptive only: nothing reads a perk for gameplay. The description is meant for the character book later.</p>
 */
public record Perk(Identifier id, Text name, Text description, Kind kind) {

    public enum Kind {
        PHYSICAL,
        MENTAL
    }
}
