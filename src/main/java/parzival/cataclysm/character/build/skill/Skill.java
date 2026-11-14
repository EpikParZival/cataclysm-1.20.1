package parzival.cataclysm.character.build.skill;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Objects;

/**
 * Something a character has learned. It belongs to the character, not to a domain or a power, and survives losing
 * their powers.
 *
 * <p>How well they know it is a {@link Proficiency}, given in their {@code CharacterBuild}, and it can be lacking
 * (Parzival can't swim).</p>
 *
 * <p>Every concrete skill is a singleton ({@code INSTANCE}).</p>
 */
public abstract class Skill {

    private final Identifier id;

    protected Skill(Identifier id) {
        this.id = Objects.requireNonNull(id, "id");
    }

    public final Identifier id() {
        return id;
    }

    public abstract Text name();

    public enum Proficiency {
        LACKING,
        AVERAGE,
        SKILLED,
        EXCEPTIONAL
    }
}
