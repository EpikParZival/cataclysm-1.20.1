package parzival.cataclysm.character.build.power;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.Objects;

/**
 * A shared system of powers (Sorcery, Telekinesis, Morphing), which several characters can have.
 *
 * <p>A power is seen through its character's domains, base first and then each overlay, unless it opts out
 * ({@link #seenThroughDomains}): god strength is not tied to a domain.</p>
 *
 * <p>Its {@link #hotbarActions} are the existing hotbar powers ({@link CharacterPower}) it is made of. Which slot
 * each sits on is still set by the character with {@code PowerSlots.assign}; this only says what belongs to what.</p>
 *
 * <p>Every concrete power is a singleton ({@code INSTANCE}).</p>
 */
public abstract class Power {

    private final Identifier id;

    protected Power(Identifier id) {
        this.id = Objects.requireNonNull(id, "id");
    }

    public final Identifier id() {
        return id;
    }

    public abstract Text name();

    /** The hotbar powers this power is made of. None by default. */
    public List<CharacterPower> hotbarActions() {
        return List.of();
    }

    /** Whether this power is seen through its character's domains. True unless a power opts out. */
    public boolean seenThroughDomains() {
        return true;
    }
}
