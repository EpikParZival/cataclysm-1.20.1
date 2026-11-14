package parzival.cataclysm.character.build.trait;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Objects;

/**
 * What a character's own body or mind is like, physical or mental, born with it or acquired later (Parzival's
 * perfectionism, Grand's cancer).
 *
 * <p>Separate from a domain's {@code Perk}, with its own {@link Kind}: a perk is what a domain gives whoever has it.
 * Unrelated to {@code MorphTraits}, which is about borrowed mob bodies.</p>
 *
 * <p>Descriptive only: nothing reads a trait for gameplay. The description is meant for the character book later.
 * Mental traits stay descriptive; physical ones may get behaviour later. Code that already does what a trait
 * describes keeps doing it on its own (Grand's {@code CancerAttack}).</p>
 *
 * <p>Every concrete trait is a singleton ({@code INSTANCE}).</p>
 */
public abstract class Trait {

    private final Identifier id;
    private final Kind kind;
    private final Origin origin;

    protected Trait(Identifier id, Kind kind, Origin origin) {
        this.id = Objects.requireNonNull(id, "id");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.origin = Objects.requireNonNull(origin, "origin");
    }

    public final Identifier id() {
        return id;
    }

    public abstract Text name();

    public abstract Text description();

    public final Kind kind() {
        return kind;
    }

    public final Origin origin() {
        return origin;
    }

    public enum Kind {
        PHYSICAL,
        MENTAL
    }

    public enum Origin {
        BORN,
        ACQUIRED
    }
}
