package parzival.cataclysm.character.build.domain;

import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.style.PowerStyle;

import java.util.List;
import java.util.Objects;

/**
 * A lens a character's powers are seen through, and the perks only it gives. Several characters can share one.
 *
 * <h2>Two layers</h2>
 * <ul>
 *   <li><b>The base</b> ({@link Layer#BASE}): exactly one per character, its species (wolf, human, piglin). Only
 *       removable in very specific circumstances.</li>
 *   <li><b>Overlays</b> ({@link Layer#OVERLAY}): any number, stacked on top of the base, gained and lost (a god of
 *       mischief, of chaos, of war; a vampire).</li>
 * </ul>
 *
 * <h2>The rules</h2>
 * <ul>
 *   <li>Powers are seen through the base first, then through each overlay in the order it was added
 *       ({@code CharacterBuild.domainsInLensOrder()}).</li>
 *   <li>Perks add up, and an overlay's perk replaces a perk with the same id from below
 *       ({@code CharacterBuild.perks()}).</li>
 *   <li>Losing an overlay falls back to what is underneath.</li>
 *   <li>An overlay too strong for its base strains it ({@link #strainOn}).</li>
 * </ul>
 *
 * <p>Perks belong to their domain and live in its package. They are not {@code Trait}s: a trait is what a character's
 * own body or mind is like, a perk is what a domain gives whoever has it.</p>
 *
 * <h2>Its style</h2>
 * <p>A domain can give everything seen through it a style ({@link #style}, 2026-12-07): how what its powers make forms
 * and goes, whether they leave sigils, what they sound like. Never the colours, which stay the character's. Given once,
 * in the domain's own class, in general terms ({@link PowerStyle}); every power, a new one too, draws its own things
 * in it, so a character with the domain has it in all their powers with nothing written for them. A character can lay
 * their own over it or in place of it ({@code PowerStyles}).</p>
 *
 * <p>Every concrete domain is a singleton ({@code INSTANCE}). Nothing else reads a domain for gameplay yet.</p>
 */
public abstract class Domain {

    private final Identifier id;
    private final Layer layer;

    protected Domain(Identifier id, Layer layer) {
        this.id = Objects.requireNonNull(id, "id");
        this.layer = Objects.requireNonNull(layer, "layer");
    }

    public final Identifier id() {
        return id;
    }

    public final Layer layer() {
        return layer;
    }

    public abstract Text name();

    /** The perks only this domain gives. None by default. */
    public List<Perk> perks() {
        return List.of();
    }

    /**
     * How everything seen through this domain looks and sounds ({@link PowerStyle}), or null to leave it to the domains
     * under it: the outermost domain with a style gives it ({@code PowerStyles}), and with none, everything is plain.
     * Return the same one every time (a constant). None by default.
     */
    @Nullable
    public PowerStyle style() {
        return null;
    }

    /** How much this domain, as an overlay, strains the given base. None by default. */
    public Strain strainOn(Domain base) {
        return Strain.NONE;
    }

    /** Which layer a domain sits on. See the class notes. */
    public enum Layer {
        BASE,
        OVERLAY
    }

    /** How hard an overlay strains the base under it. */
    public enum Strain {
        NONE,
        LIGHT,
        HEAVY
    }
}
