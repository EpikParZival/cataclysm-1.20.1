package parzival.cataclysm.character.build;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import parzival.cataclysm.character.build.domain.Domain;
import parzival.cataclysm.character.build.domain.Perk;
import parzival.cataclysm.character.build.essence.Essence;
import parzival.cataclysm.character.build.lineage.Lineage;
import parzival.cataclysm.character.build.lineage.Standing;
import parzival.cataclysm.character.build.power.Power;
import parzival.cataclysm.character.build.skill.Skill;
import parzival.cataclysm.character.build.style.PowerStyle;
import parzival.cataclysm.character.build.trait.Trait;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * What a character is built from: a base {@link Domain} and its overlays, {@link Power}s, {@link Skill}s with how well
 * they are known, and {@link Trait}s; and (2026-12-06) where they come from ({@link Lineage}), what their pantheon's
 * myths would call them ({@link Standing}), and their {@link Essence}. Immutable; made with {@link #builder()}.
 *
 * <p>The base may be left unset while a character's species is not decided, and is then {@link Optional#empty()};
 * so may the lineage and the standing.</p>
 *
 * <p>And their own power style, if they have one (2026-12-08: "character styles, thay overshadow any domain style, and
 * or combines the domain style with the character style, so we can have variation per character, this should be able
 * to be determined in the character classes"): {@link Builder#style} on top of their domains' style,
 * {@link Builder#styleInstead} in place of it ({@code PowerStyles}).</p>
 *
 * <p>Defined by each character's {@code register()} into {@link CharacterBuilds}. Read for their style, and the
 * domains their powers are seen through, which give the powers theirs; nothing else reads it for gameplay yet.</p>
 */
public final class CharacterBuild {

    @Nullable
    private final Domain base;
    private final List<Domain> overlays;
    private final List<Power> powers;
    private final Map<Skill, Skill.Proficiency> skills;
    private final List<Trait> traits;
    @Nullable
    private final Lineage lineage;
    @Nullable
    private final Standing standing;
    private final List<Essence> essences;
    @Nullable
    private final PowerStyle style;
    private final boolean styleInstead;

    private CharacterBuild(Builder builder) {
        this.base = builder.base;
        this.lineage = builder.lineage;
        this.standing = builder.standing;
        this.essences = List.copyOf(builder.essences);
        this.overlays = List.copyOf(builder.overlays);
        this.powers = List.copyOf(builder.powers);
        this.skills = Collections.unmodifiableMap(new LinkedHashMap<>(builder.skills));
        this.traits = List.copyOf(builder.traits);
        this.style = builder.style;
        this.styleInstead = builder.styleInstead;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The species, if it is decided. */
    public Optional<Domain> base() {
        return Optional.ofNullable(base);
    }

    /** The overlays, in the order they were added. */
    public List<Domain> overlays() {
        return overlays;
    }

    public List<Power> powers() {
        return powers;
    }

    /** Every skill with how well it is known, in the order they were added. */
    public Map<Skill, Skill.Proficiency> skills() {
        return skills;
    }

    public Optional<Skill.Proficiency> proficiency(Skill skill) {
        return Optional.ofNullable(skills.get(skill));
    }

    public List<Trait> traits() {
        return traits;
    }

    /** Where they come from, if it is decided. */
    public Optional<Lineage> lineage() {
        return Optional.ofNullable(lineage);
    }

    /** What their pantheon's myths would call them, if it is decided. */
    public Optional<Standing> standing() {
        return Optional.ofNullable(standing);
    }

    /** Their own power style, or null: theirs is their domains' alone. */
    @Nullable
    public PowerStyle style() {
        return style;
    }

    /** Whether their own style overshadows their domains' (in place of it) rather than combining with it (on top). */
    public boolean styleInstead() {
        return styleInstead;
    }

    /** Their essence, a kind at a time, in the order added. */
    public List<Essence> essences() {
        return essences;
    }

    public Optional<Essence> essence(Essence.Kind kind) {
        return essences.stream().filter(essence -> essence.kind() == kind).findFirst();
    }

    /** The order powers are seen through the domains in: the base first (if set), then each overlay as added. */
    public List<Domain> domainsInLensOrder() {
        List<Domain> lens = new ArrayList<>(overlays.size() + 1);
        if (base != null) {
            lens.add(base);
        }
        lens.addAll(overlays);
        return Collections.unmodifiableList(lens);
    }

    /**
     * Every perk of every domain, merged in lens order. A later perk with the same id replaces the earlier one, and
     * takes its place in the list.
     */
    public List<Perk> perks() {
        Map<Identifier, Perk> merged = new LinkedHashMap<>();
        for (Domain domain : domainsInLensOrder()) {
            for (Perk perk : domain.perks()) {
                merged.put(perk.id(), perk);
            }
        }
        return List.copyOf(merged.values());
    }

    public static final class Builder {

        @Nullable
        private Domain base;
        private final List<Domain> overlays = new ArrayList<>();
        private final List<Power> powers = new ArrayList<>();
        private final Map<Skill, Skill.Proficiency> skills = new LinkedHashMap<>();
        private final List<Trait> traits = new ArrayList<>();
        @Nullable
        private Lineage lineage;
        @Nullable
        private Standing standing;
        private final List<Essence> essences = new ArrayList<>();
        @Nullable
        private PowerStyle style;
        private boolean styleInstead;

        private Builder() {
        }

        public Builder lineage(Lineage lineage) {
            this.lineage = Objects.requireNonNull(lineage, "lineage");
            return this;
        }

        public Builder standing(Standing standing) {
            this.standing = Objects.requireNonNull(standing, "standing");
            return this;
        }

        /** Their essence of one kind. Throws if that kind was already given. */
        public Builder essence(Essence essence) {
            Objects.requireNonNull(essence, "essence");
            for (Essence had : essences) {
                if (had.kind() == essence.kind()) throw new IllegalArgumentException("Essence given twice: " + essence.kind());
            }
            essences.add(essence);
            return this;
        }

        /** The species. Throws if given an overlay. */
        public Builder base(Domain domain) {
            Objects.requireNonNull(domain, "domain");
            if (domain.layer() != Domain.Layer.BASE) {
                throw new IllegalArgumentException("Not a base domain: " + domain.id());
            }
            this.base = domain;
            return this;
        }

        /** An overlay on top of the base, after any added before it. Throws if given a base. */
        public Builder overlay(Domain domain) {
            Objects.requireNonNull(domain, "domain");
            if (domain.layer() != Domain.Layer.OVERLAY) {
                throw new IllegalArgumentException("Not an overlay domain: " + domain.id());
            }
            overlays.add(domain);
            return this;
        }

        public Builder power(Power power) {
            powers.add(Objects.requireNonNull(power, "power"));
            return this;
        }

        public Builder skill(Skill skill, Skill.Proficiency proficiency) {
            skills.put(Objects.requireNonNull(skill, "skill"), Objects.requireNonNull(proficiency, "proficiency"));
            return this;
        }

        public Builder trait(Trait trait) {
            traits.add(Objects.requireNonNull(trait, "trait"));
            return this;
        }

        /**
         * Their own touch on their domains' style, combined with it: each trait it sets is theirs, the rest stay the
         * domains'. {@code .style(PowerStyle.builder().sigils(true).build())}. Throws if they already have a style.
         */
        public Builder style(PowerStyle style) {
            return ownStyle(style, false);
        }

        /**
         * A style of their own that overshadows their domains', whatever those give: a trait it leaves unset is plain,
         * not the domains'. Throws if they already have a style.
         */
        public Builder styleInstead(PowerStyle style) {
            return ownStyle(style, true);
        }

        private Builder ownStyle(PowerStyle style, boolean instead) {
            if (this.style != null) throw new IllegalStateException("A character has one style of their own");
            this.style = Objects.requireNonNull(style, "style");
            this.styleInstead = instead;
            return this;
        }

        public CharacterBuild build() {
            return new CharacterBuild(this);
        }
    }
}
